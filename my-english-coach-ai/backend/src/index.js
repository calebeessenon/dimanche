// Relais personnel : il garde les clés Claude et Azure côté serveur et ne laisse passer
// que les requêtes de l'application, authentifiées par APP_TOKEN.

const MODELS = new Set(["claude-opus-5-6", "claude-sonnet-5-6", "claude-haiku-5-5"]);
const FIELDS = new Set(["model", "max_tokens", "system", "messages", "cache_control", "output_config", "fallbacks"]);
const MAX_TOKENS = 16000;
const MAX_JSON_BYTES = 400_000;
const MAX_AUDIO_BYTES = 2_000_000; // environ 60 s en WAV 16 kHz mono

const json = (status, message) =>
  Response.json({ type: "error", error: { type: "backend_error", message } }, { status, headers: { "cache-control": "no-store" } });

/** Compare des empreintes de même longueur, sans révéler par le temps de réponse où diffèrent les jetons. */
async function sameToken(given, expected) {
  const digest = async (s) => new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
  const [a, b] = await Promise.all([digest(given), digest(expected)]);
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

/** Lit le corps en s'arrêtant à la limite : l'en-tête content-length peut être absent ou faux. */
async function readLimited(request, limit) {
  if (!request.body) return new Uint8Array();
  const chunks = [];
  let size = 0;
  for await (const chunk of request.body) {
    size += chunk.byteLength;
    if (size > limit) return null;
    chunks.push(chunk);
  }
  const out = new Uint8Array(size);
  let at = 0;
  for (const c of chunks) { out.set(c, at); at += c.byteLength; }
  return out;
}

/** Limite indicative : KV n'est pas atomique, quelques requêtes simultanées peuvent passer en plus. */
async function overDailyLimit(env) {
  const limit = Number(env.DAILY_LIMIT);
  if (!env.USAGE || !(limit > 0)) return false;
  const key = `usage:${new Date().toISOString().slice(0, 10)}`;
  const used = Number(await env.USAGE.get(key)) || 0;
  if (used >= limit) return true;
  await env.USAGE.put(key, String(used + 1), { expirationTtl: 172800 });
  return false;
}

const relay = (upstream) =>
  new Response(upstream.body, {
    status: upstream.status,
    headers: { "content-type": upstream.headers.get("content-type") ?? "application/json", "cache-control": "no-store" },
  });

async function messages(request, env) {
  const raw = await readLimited(request, MAX_JSON_BYTES);
  if (!raw) return json(413, "Conversation trop longue. Commence-en une nouvelle.");
  let body;
  try { body = JSON.parse(new TextDecoder().decode(raw)); } catch { return json(400, "JSON invalide."); }
  if (!body || typeof body !== "object" || !Array.isArray(body.messages)) return json(400, "Champ messages manquant.");
  const unknown = Object.keys(body).find((k) => !FIELDS.has(k));
  if (unknown) return json(400, `Champ non autorisé : ${unknown}.`);
  if (!MODELS.has(body.model)) return json(400, "Modèle non autorisé par le backend.");
  if (!Number.isInteger(body.max_tokens) || body.max_tokens < 1 || body.max_tokens > MAX_TOKENS) return json(400, "max_tokens hors limite.");
  if (await overDailyLimit(env)) return json(429, "Quota du jour atteint.");

  const headers = { "content-type": "application/json", "x-api-key": env.ANTHROPIC_API_KEY, "anthropic-version": "2026-10-21" };
  if (body.fallbacks) headers["anthropic-beta"] = "server-side-fallback-2026-07-01";
  return relay(await fetch("https://api.anthropic.com/v1/messages", { method: "POST", headers, body: raw }));
}

async function pronunciation(request, env) {
  if (!env.AZURE_SPEECH_KEY || !/^[a-z0-9]+$/.test(env.AZURE_REGION ?? "")) return json(501, "Azure n'est pas configuré sur le backend.");
  const config = request.headers.get("pronunciation-assessment") ?? "";
  if (!/^[A-Za-z0-9+/=]{1,4000}$/.test(config)) return json(400, "En-tête Pronunciation-Assessment invalide.");
  const audio = await readLimited(request, MAX_AUDIO_BYTES);
  if (!audio) return json(413, "Enregistrement trop long.");
  if (audio.byteLength < 44) return json(400, "Enregistrement vide.");
  if (await overDailyLimit(env)) return json(429, "Quota du jour atteint.");
  const url = `https://${env.AZURE_REGION}.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1?language=en-GB&format=detailed`;
  const upstream = await fetch(url, {
    method: "POST",
    headers: {
      "content-type": "audio/wav; codecs=audio/pcm; samplerate=16000",
      accept: "application/json",
      "ocp-apim-subscription-key": env.AZURE_SPEECH_KEY,
      "pronunciation-assessment": config,
    },
    body: audio,
  });
  return relay(upstream);
}

const ROUTES = { "/v1/messages": messages, "/v1/pronunciation": pronunciation };

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname;
    if (path === "/health") return Response.json({ ok: true });
    const route = ROUTES[path];
    if (!route) return json(404, "Adresse inconnue.");
    if (request.method !== "POST") return json(405, "Utilise POST.");
    if (!env.ANTHROPIC_API_KEY || !env.APP_TOKEN || env.APP_TOKEN.length < 24) {
      return json(500, "Backend incomplet : enregistre ANTHROPIC_API_KEY et un APP_TOKEN d'au moins 24 caractères.");
    }
    const given = (request.headers.get("authorization") ?? "").replace(/^Bearer /, "");
    if (!(await sameToken(given, env.APP_TOKEN))) return json(401, "Jeton refusé.");
    try {
      return await route(request, env);
    } catch (e) {
      console.error("relay", e?.name);
      return json(502, "Le service distant ne répond pas.");
    }
  },
};

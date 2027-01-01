import assert from "node:assert/strict";
import { afterEach, beforeEach, test } from "node:test";
import worker from "../src/index.js";

const TOKEN = "jeton-de-test-assez-long-1234567890";
const env = { ANTHROPIC_API_KEY: "cle-claude", APP_TOKEN: TOKEN, AZURE_SPEECH_KEY: "cle-azure", AZURE_REGION: "westeurope" };
const body = { model: "claude-opus-5-6", max_tokens: 8000, messages: [{ role: "user", content: "Hi" }], fallbacks: "default" };
const realFetch = globalThis.fetch;
let calls;

beforeEach(() => {
  calls = [];
  globalThis.fetch = async (url, init) => { calls.push({ url, init }); return Response.json({ ok: 1 }, { status: 200, headers: { "x-interne": "a" } }); };
});
afterEach(() => { globalThis.fetch = realFetch; });

const post = (path, data, headers = {}, e = env) =>
  worker.fetch(new Request(`https://b.test${path}`, { method: "POST", body: data, headers: { authorization: `Bearer ${TOKEN}`, ...headers } }), e);

test("relaie vers Claude avec la clé du serveur", async () => {
  const r = await post("/v1/messages", JSON.stringify(body));
  assert.equal(r.status, 200);
  assert.equal(calls[0].url, "https://api.anthropic.com/v1/messages");
  assert.equal(calls[0].init.headers["x-api-key"], "cle-claude");
  assert.ok(calls[0].init.headers["anthropic-beta"]);
  assert.equal(calls[0].init.headers.authorization, undefined);
  assert.equal(r.headers.get("x-interne"), null);
});

test("refuse sans le bon jeton, sans rien envoyer", async () => {
  for (const authorization of ["", "Bearer faux", `Bearer ${TOKEN}x`]) {
    assert.equal((await post("/v1/messages", JSON.stringify(body), { authorization })).status, 401);
  }
  assert.equal(calls.length, 0);
});

test("refuse un backend mal configuré", async () => {
  assert.equal((await post("/v1/messages", "{}", {}, { ...env, APP_TOKEN: "" })).status, 500);
  assert.equal((await post("/v1/messages", "{}", { authorization: "Bearer court" }, { ...env, APP_TOKEN: "court" })).status, 500);
});

test("limite modèle, jetons, champs et taille", async () => {
  const bad = [{ ...body, model: "autre" }, { ...body, max_tokens: 64000 }, { ...body, max_tokens: "8000" }, { ...body, tools: [] }, { ...body, messages: "x" }, null];
  for (const b of bad) assert.equal((await post("/v1/messages", JSON.stringify(b))).status, 400);
  assert.equal((await post("/v1/messages", "{")).status, 400);
  assert.equal((await post("/v1/messages", "a".repeat(400_001))).status, 413);
  assert.equal(calls.length, 0);
});

test("quota quotidien", async () => {
  const store = new Map();
  const USAGE = { get: async (k) => store.get(k) ?? null, put: async (k, v) => { store.set(k, v); } };
  const e = { ...env, USAGE, DAILY_LIMIT: "2" };
  const codes = [];
  for (let i = 0; i < 3; i++) codes.push((await post("/v1/messages", JSON.stringify(body), {}, e)).status);
  assert.deepEqual(codes, [200, 200, 429]);
});

test("relaie l'analyse phonétique", async () => {
  const headers = { "pronunciation-assessment": "eyJhIjoxfQ==" };
  const r = await post("/v1/pronunciation", new Uint8Array(200), headers);
  assert.equal(r.status, 200);
  assert.match(calls[0].url, /^https:\/\/westeurope\.stt\.speech\.microsoft\.com\/.*language=en-GB/);
  assert.equal(calls[0].init.headers["ocp-apim-subscription-key"], "cle-azure");
  assert.equal((await post("/v1/pronunciation", new Uint8Array(200))).status, 400);
  assert.equal((await post("/v1/pronunciation", new Uint8Array(2_000_001), headers)).status, 413);
  assert.equal((await post("/v1/pronunciation", new Uint8Array(200), headers, { ...env, AZURE_SPEECH_KEY: undefined })).status, 501);
});

test("routes et pannes", async () => {
  assert.equal((await worker.fetch(new Request("https://b.test/health"), env)).status, 200);
  assert.equal((await worker.fetch(new Request("https://b.test/v1/messages"), env)).status, 405);
  assert.equal((await post("/autre", "{}")).status, 404);
  globalThis.fetch = async () => { throw new TypeError("réseau"); };
  const r = await post("/v1/messages", JSON.stringify(body));
  assert.equal(r.status, 502);
  assert.ok(!(await r.text()).includes("cle-claude"));
});

package com.myenglishcoach.ai.ai

import com.myenglishcoach.ai.data.AiMode
import com.myenglishcoach.ai.data.ClaudeModel
import com.myenglishcoach.ai.data.Secret
import com.myenglishcoach.ai.data.SecretStore
import com.myenglishcoach.ai.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Erreur déjà formulée en français pour l'utilisateur. */
class AiException(message: String, val needsSetup: Boolean = false) : Exception(message)

data class ChatTurn(val fromUser: Boolean, val content: String)

/** OkHttp sans thread bloqué, annulé si la coroutine l'est. */
suspend fun OkHttpClient.await(request: Request): Response = suspendCancellableCoroutine { cont ->
    val call = newCall(request)
    cont.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
}

/**
 * Appel de l'API Messages, en direct avec la clé de l'utilisateur ou via le backend personnel.
 * L'API est appelée en HTTP : le SDK Java officiel (Jackson, kotlin-reflect) alourdirait trop l'APK.
 */
class ClaudeClient(
    private val http: OkHttpClient,
    private val secrets: SecretStore,
    private val settings: () -> Settings,
    private val directUrl: String = "https://api.anthropic.com/v1/messages",
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = http.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

    fun isConfigured(): Boolean = when (settings().aiMode) {
        AiMode.DIRECT -> secrets.get(Secret.CLAUDE_KEY) != null
        AiMode.BACKEND -> settings().backendUrl.isNotBlank() && secrets.get(Secret.BACKEND_TOKEN) != null
    }

    /** Renvoie un objet JSON conforme à [schema]. */
    suspend fun structured(
        system: String,
        turns: List<ChatTurn>,
        schema: JsonObject,
        effort: String,
        maxTokens: Int = 8000,
    ): JsonObject {
        val body = body(system, turns, schema, effort, maxTokens).toString()
        repeat(MAX_ATTEMPTS) { attempt ->
            val last = attempt == MAX_ATTEMPTS - 1
            val (code, text) = try {
                send(body)
            } catch (e: IOException) {
                if (last) throw AiException("Connexion impossible. Vérifie ta connexion Internet, puis réessaie.")
                delay(RETRY_DELAY_MS shl attempt)
                return@repeat
            }
            if (code in 200..299) {
                parse(text)?.let { return it }
                if (last) throw AiException("La réponse du professeur est incomplète. Réessaie.")
            } else {
                if (last || code !in RETRYABLE) throw httpError(code, text)
                delay(RETRY_DELAY_MS shl attempt)
            }
        }
        throw AiException("Le professeur ne répond pas. Réessaie.")
    }

    private fun body(system: String, turns: List<ChatTurn>, schema: JsonObject, effort: String, maxTokens: Int): JsonObject {
        val model = ClaudeModel.byId(settings().model)
        return buildJsonObject {
            put("model", model.id)
            put("max_tokens", maxTokens)
            put("system", system)
            // Cache automatique : l'historique déjà envoyé est facturé au tarif réduit.
            putJsonObject("cache_control") { put("type", "ephemeral") }
            put("messages", buildJsonArray {
                turns.forEach { turn ->
                    add(buildJsonObject {
                        put("role", if (turn.fromUser) "user" else "assistant")
                        put("content", turn.content)
                    })
                }
            })
            putJsonObject("output_config") {
                put("effort", effort)
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", schema)
                }
            }
            if (model.serverFallback) put("fallbacks", "default")
        }
    }

    private suspend fun send(body: String): Pair<Int, String> {
        val s = settings()
        val builder = Request.Builder()
        when (s.aiMode) {
            AiMode.DIRECT -> {
                val key = secrets.get(Secret.CLAUDE_KEY)
                    ?: throw AiException("Ajoute ta clé API Claude dans Paramètres pour parler avec le professeur.", needsSetup = true)
                builder.url(directUrl).header("x-api-key", key)
            }
            AiMode.BACKEND -> {
                val token = secrets.get(Secret.BACKEND_TOKEN)
                val url = backendEndpoint(s.backendUrl, "v1/messages")
                if (token == null || url == null) {
                    throw AiException("Renseigne l'adresse https et le jeton de ton backend dans Paramètres.", needsSetup = true)
                }
                builder.url(url).header("Authorization", "Bearer $token")
            }
        }
        builder.header("anthropic-version", "2026-10-21")
        if (ClaudeModel.byId(s.model).serverFallback) builder.header("anthropic-beta", "server-side-fallback-2026-07-01")
        val request = builder.post(body.toRequestBody("application/json".toMediaType())).build()
        return withContext(Dispatchers.IO) {
            client.await(request).use { it.code to it.body?.string().orEmpty() }
        }
    }

    /** null si la réponse est inexploitable (schéma non respecté, coupée) et mérite un nouvel essai. */
    private fun parse(text: String): JsonObject? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        when (root["stop_reason"]?.jsonPrimitive?.contentOrNull) {
            "refusal" -> throw AiException("Le professeur ne peut pas répondre à ce message. Reformule-le ou change de sujet.")
            "end_turn", "stop_sequence" -> Unit
            else -> return null
        }
        val blocks = root["content"] as? JsonArray ?: return null
        // En cas de bascule de modèle, seul le texte écrit après la bascule compte.
        val start = blocks.indexOfLast { it.type() == "fallback" } + 1
        val answer = blocks.drop(start).filter { it.type() == "text" }
            .joinToString("") { (it.jsonObject["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
        return runCatching { json.parseToJsonElement(answer).jsonObject }.getOrNull()
    }

    private fun kotlinx.serialization.json.JsonElement.type() =
        (jsonObject["type"] as? JsonPrimitive)?.contentOrNull

    private fun httpError(code: Int, text: String): AiException {
        val detail = runCatching {
            json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull().orEmpty()
        return when {
            code == 401 || code == 403 ->
                AiException("Clé ou jeton refusé. Vérifie-le dans Paramètres.", needsSetup = true)
            detail.contains("credit balance", ignoreCase = true) ->
                AiException("Ton crédit API Claude est épuisé. Recharge-le sur platform.claude.com.", needsSetup = true)
            code == 429 -> AiException("Trop de demandes ou quota du jour atteint. Patiente un peu, puis réessaie.")
            code >= 500 -> AiException("Le service IA est momentanément indisponible. Réessaie dans un instant.")
            else -> AiException("Erreur $code du service IA. ${detail.take(160)}".trim())
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val RETRY_DELAY_MS = 600L
        val RETRYABLE = setOf(408, 409, 429, 500, 502, 503, 504, 529)
    }
}

/** Seules les adresses https sont acceptées, pour ne jamais envoyer un jeton en clair. */
internal fun backendEndpoint(base: String, path: String) =
    base.trim().trimEnd('/').toHttpUrlOrNull()
        ?.takeIf { it.isHttps || it.host == "localhost" }
        ?.newBuilder()?.addPathSegments(path)?.build()

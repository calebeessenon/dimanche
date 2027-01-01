package com.myenglishcoach.ai.voice

import android.util.Base64
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.await
import com.myenglishcoach.ai.ai.backendEndpoint
import com.myenglishcoach.ai.data.AiMode
import com.myenglishcoach.ai.data.Secret
import com.myenglishcoach.ai.data.SecretStore
import com.myenglishcoach.ai.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class WordScore(val word: String, val score: Int, val error: String)

/** Mesure acoustique : le son est comparé au texte de référence, phonème par phonème. */
data class PronunciationResult(
    val overall: Int,
    val accuracy: Int,
    val fluency: Int,
    val completeness: Int,
    val words: List<WordScore>,
)

interface PronunciationScorer {
    fun isConfigured(): Boolean
    suspend fun score(wav: File, reference: String): PronunciationResult
}

/** Azure Pronunciation Assessment (REST, audio court), avec une référence britannique en-GB. */
class AzurePronunciation(
    http: OkHttpClient,
    private val secrets: SecretStore,
    private val settings: () -> Settings,
    private val directUrl: (region: String) -> String = { "https://$it.stt.speech.microsoft.com/" },
) : PronunciationScorer {
    private val client = http.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    override fun isConfigured(): Boolean {
        val s = settings()
        if (s.azureRegion.isNotBlank() && secrets.get(Secret.AZURE_KEY) != null) return true
        // En mode backend, la clé Azure peut vivre côté serveur : la région « backend » l'indique.
        return s.aiMode == AiMode.BACKEND && s.azureRegion == BACKEND_REGION && secrets.get(Secret.BACKEND_TOKEN) != null
    }

    override suspend fun score(wav: File, reference: String): PronunciationResult {
        val s = settings()
        val config = buildJsonObject {
            put("ReferenceText", reference)
            put("GradingSystem", "HundredMark")
            put("Granularity", "Phoneme")
            put("Dimension", "Comprehensive")
            put("EnableMiscue", "True")
        }.toString()
        val builder = Request.Builder()
            .header("Pronunciation-Assessment", Base64.encodeToString(config.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            .header("Accept", "application/json")
        if (s.aiMode == AiMode.BACKEND && s.azureRegion == BACKEND_REGION) {
            val url = backendEndpoint(s.backendUrl, "v1/pronunciation")
                ?: throw AiException("L'adresse du backend est invalide.", needsSetup = true)
            builder.url(url).header("Authorization", "Bearer ${secrets.get(Secret.BACKEND_TOKEN).orEmpty()}")
        } else {
            if (!s.azureRegion.matches(Regex("[a-z0-9]+"))) {
                throw AiException("La région Azure est invalide (exemple : westeurope).", needsSetup = true)
            }
            val base = directUrl(s.azureRegion)
            builder.url("${base}speech/recognition/conversation/cognitiveservices/v1?language=en-GB&format=detailed")
                .header("Ocp-Apim-Subscription-Key", secrets.get(Secret.AZURE_KEY).orEmpty())
        }
        // OkHttp refuse de lire ce type (« / » sans guillemets), pourtant exigé par Azure : on l'écrit en en-tête.
        builder.header("Content-Type", "audio/wav; codecs=audio/pcm; samplerate=16000")
        val body = wav.asRequestBody(null)
        val (code, text) = try {
            withContext(Dispatchers.IO) { client.await(builder.post(body).build()).use { it.code to it.body?.string().orEmpty() } }
        } catch (e: IOException) {
            throw AiException("Connexion impossible : l'analyse phonétique a besoin d'Internet.")
        }
        return when {
            code == 401 || code == 403 -> throw AiException("Clé ou région Azure refusée. Vérifie-les dans Paramètres.", needsSetup = true)
            code == 429 -> throw AiException("Quota d'analyse phonétique atteint. Réessaie plus tard.")
            code !in 200..299 -> throw AiException("L'analyse phonétique a échoué (erreur $code).")
            else -> parse(text) ?: throw AiException("Aucune parole reconnue. Rapproche-toi du micro et recommence.")
        }
    }

    private fun parse(text: String): PronunciationResult? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val best = (root["NBest"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return null
        val overall = best.assessment("PronScore") ?: return null
        val words = (best["Words"] as? JsonArray).orEmpty().map { it.jsonObject }.map { w ->
            WordScore(
                word = (w["Word"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                score = w.assessment("AccuracyScore") ?: 0,
                error = ((w["PronunciationAssessment"] as? JsonObject)?.get("ErrorType") ?: w["ErrorType"])
                    .let { it as? JsonPrimitive }?.contentOrNull ?: "None",
            )
        }
        return PronunciationResult(
            overall, best.assessment("AccuracyScore") ?: overall, best.assessment("FluencyScore") ?: overall,
            best.assessment("CompletenessScore") ?: overall, words,
        )
    }

    /** Selon la version de l'API, les notes sont à plat ou dans « PronunciationAssessment ». */
    private fun JsonObject.assessment(name: String): Int? =
        ((this["PronunciationAssessment"] as? JsonObject)?.get(name) ?: this[name])
            .let { it as? JsonPrimitive }?.doubleOrNull?.roundToInt()

    companion object {
        const val BACKEND_REGION = "backend"
    }
}

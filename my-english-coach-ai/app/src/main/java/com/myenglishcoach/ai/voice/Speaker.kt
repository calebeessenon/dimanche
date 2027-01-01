package com.myenglishcoach.ai.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.myenglishcoach.ai.data.AudioRoute
import com.myenglishcoach.ai.data.Settings
import com.myenglishcoach.ai.data.VoiceGender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class Accent(val locale: Locale) {
    BRITISH(Locale.UK), AMERICAN(Locale.US), FRENCH(Locale.FRANCE)
}

enum class SpeakerStatus { LOADING, READY, NO_BRITISH_VOICE, UNAVAILABLE }

data class VoiceOption(val id: String, val gender: VoiceGender?, val needsNetwork: Boolean)

interface Speaker {
    val status: StateFlow<SpeakerStatus>

    /**
     * Prononce [text] et rend la main à la fin. Renvoie false si la voix a échoué ou a été interrompue.
     * [alternate] choisit l'autre voix britannique, pour les dialogues.
     */
    suspend fun speak(text: String, accent: Accent = Accent.BRITISH, speed: Float? = null, alternate: Boolean = false): Boolean
    fun stop()
    fun voices(): List<VoiceOption>
    suspend fun preview(voiceId: String)
}

/** Genre des voix Google en-GB, d'après leur identifiant. Non documenté par Google : l'utilisateur peut choisir à l'oreille. */
internal fun guessGender(voiceId: String): VoiceGender? = when {
    Regex("x-(gba|gbc|gbg|fis)").containsMatchIn(voiceId) -> VoiceGender.FEMALE
    Regex("x-(gbb|gbd|rjs)").containsMatchIn(voiceId) -> VoiceGender.MALE
    Regex("female", RegexOption.IGNORE_CASE).containsMatchIn(voiceId) -> VoiceGender.FEMALE
    Regex("male", RegexOption.IGNORE_CASE).containsMatchIn(voiceId) -> VoiceGender.MALE
    else -> null
}

class AndroidSpeaker(
    private val context: Context,
    private val settings: () -> Settings,
) : Speaker {
    override val status = MutableStateFlow(SpeakerStatus.LOADING)
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private lateinit var tts: TextToSpeech

    /** Le moteur Google donne les meilleures voix britanniques ; sinon, moteur par défaut du téléphone. */
    fun start() {
        val installed = context.packageManager.queryIntentServices(
            android.content.Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0,
        ).map { it.serviceInfo.packageName }
        val engine = GOOGLE_ENGINE.takeIf { it in installed }
        tts = TextToSpeech(context, { code -> onInit(code) }, engine)
    }

    private fun onInit(code: Int) {
        if (code != TextToSpeech.SUCCESS) {
            status.value = SpeakerStatus.UNAVAILABLE
            ready.complete(false)
            return
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) = finish(id, true)
            override fun onStop(id: String, interrupted: Boolean) = finish(id, false)
            @Deprecated("Ancienne signature, encore abstraite")
            override fun onError(id: String) = finish(id, false)
            override fun onError(id: String, errorCode: Int) = finish(id, false)
        })
        val support = tts.isLanguageAvailable(Locale.UK)
        status.value = if (support >= TextToSpeech.LANG_COUNTRY_AVAILABLE) SpeakerStatus.READY else SpeakerStatus.NO_BRITISH_VOICE
        ready.complete(true)
    }

    private fun finish(id: String, ok: Boolean) {
        pending.remove(id)?.complete(ok)
    }

    override fun voices(): List<VoiceOption> = british().map {
        VoiceOption(it.name, guessGender(it.name), it.isNetworkConnectionRequired)
    }

    private fun british(): List<Voice> {
        if (!::tts.isInitialized || status.value != SpeakerStatus.READY) return emptyList()
        return runCatching { tts.voices.orEmpty() }.getOrDefault(emptySet())
            .filter { it.locale.language == "en" && it.locale.country in setOf("GB", "GBR") }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.isNetworkConnectionRequired }.thenBy { it.name })
    }

    private fun pickBritish(gender: VoiceGender): Voice? {
        val all = british()
        val chosen = if (gender == VoiceGender.FEMALE) settings().femaleVoice else settings().maleVoice
        return all.firstOrNull { it.name == chosen }
            ?: all.firstOrNull { guessGender(it.name) == gender && !it.isNetworkConnectionRequired }
            ?: all.firstOrNull { guessGender(it.name) == gender }
            ?: all.firstOrNull()
    }

    override suspend fun speak(text: String, accent: Accent, speed: Float?, alternate: Boolean): Boolean {
        val gender = settings().gender.let { if (alternate) it.other() else it }
        return say(text, accent, speed) { if (accent == Accent.BRITISH) pickBritish(gender) else null }
    }

    override suspend fun preview(voiceId: String) {
        say("Hello! I'm your English teacher. Shall we begin?", Accent.BRITISH, null) { british().firstOrNull { it.name == voiceId } }
    }

    private suspend fun say(text: String, accent: Accent, speed: Float?, voice: () -> Voice?): Boolean {
        if (text.isBlank()) return true
        if (!ready.await()) return false
        // setLanguage remet la voix par défaut de la langue ; on affine ensuite avec la voix choisie.
        if (tts.setLanguage(accent.locale) < TextToSpeech.LANG_AVAILABLE) return false
        voice()?.let { tts.voice = it }
        tts.setSpeechRate(speed ?: if (accent == Accent.FRENCH) 1.0f else settings().speed)
        val usage = if (settings().audioRoute == AudioRoute.AUTO) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_VOICE_COMMUNICATION
        tts.setAudioAttributes(
            AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Boolean>()
        pending[id] = done
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) finish(id, false)
        try {
            return done.await()
        } finally {
            // Coroutine annulée en pleine phrase : l'utilisateur a interrompu le professeur.
            if (pending.remove(id) != null) tts.stop()
        }
    }

    override fun stop() {
        if (::tts.isInitialized) tts.stop()
        pending.keys.toList().forEach { finish(it, false) }
    }

    private companion object {
        const val GOOGLE_ENGINE = "com.google.android.tts"
    }
}

fun VoiceGender.other() = if (this == VoiceGender.FEMALE) VoiceGender.MALE else VoiceGender.FEMALE

package com.myenglishcoach.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

sealed interface SpeechEvent {
    data class Partial(val text: String) : SpeechEvent
    /** Niveau sonore entre 0 et 1, pour animer le micro. */
    data class Level(val value: Float) : SpeechEvent
    data class Final(val text: String) : SpeechEvent
    /** [silence] : rien n'a été dit. Sinon, [message] explique le problème en français. */
    data class Failed(val silence: Boolean, val message: String) : SpeechEvent
}

interface SpeechInput {
    fun isAvailable(): Boolean

    /**
     * Écoute en anglais britannique jusqu'à un [SpeechEvent.Final] ou un [SpeechEvent.Failed].
     * [autoStop] : la réponse part après [patienceMs] de silence ; sinon, il faut appeler [finish].
     */
    fun listen(autoStop: Boolean, patienceMs: Long): Flow<SpeechEvent>
    fun finish()
}

/**
 * Le moteur Android s'arrête à la première hésitation. Pour un apprenant, c'est trop tôt :
 * on relance donc l'écoute et on assemble les morceaux jusqu'à une vraie fin de réponse.
 */
class AndroidSpeechInput(private val context: Context) : SpeechInput {
    private var session: Session? = null

    override fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    override fun listen(autoStop: Boolean, patienceMs: Long): Flow<SpeechEvent> = callbackFlow {
        if (!isAvailable()) {
            trySend(SpeechEvent.Failed(false, "Aucune reconnaissance vocale. Installe ou active « Services vocaux de Google », puis réessaie."))
            close()
            return@callbackFlow
        }
        val current = Session(this, autoStop, patienceMs)
        session = current
        current.start()
        awaitClose {
            if (session === current) session = null
            current.release()
        }
    }.buffer(64).flowOn(Dispatchers.Main.immediate)

    override fun finish() {
        session?.finish()
    }

    private inner class Session(
        private val out: ProducerScope<SpeechEvent>,
        private val autoStop: Boolean,
        private val patienceMs: Long,
    ) : RecognitionListener {
        private val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        private val segments = mutableListOf<String>()
        private var partial = ""
        private var finishing = false
        private var silentRounds = 0
        private var busyRetries = 0
        private var ended = false
        private var timer: Job? = null

        private val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-GB")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Simple indication : certains moteurs l'ignorent, d'où l'assemblage ci-dessus.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, patienceMs)
        }

        fun start() {
            recognizer.setRecognitionListener(this)
            recognizer.startListening(intent)
        }

        private fun text() = (segments + partial).filter { it.isNotBlank() }.joinToString(" ").trim()

        private fun end(event: SpeechEvent) {
            if (ended) return
            ended = true
            timer?.cancel()
            out.trySend(event)
            out.close()
        }

        private fun endWithText() {
            val said = text()
            end(if (said.isEmpty()) SpeechEvent.Failed(true, "Je n'ai rien entendu.") else SpeechEvent.Final(said))
        }

        private fun after(ms: Long, action: () -> Unit) {
            timer?.cancel()
            timer = out.launch { delay(ms); action() }
        }

        fun finish() {
            if (ended || finishing) return
            finishing = true
            recognizer.stopListening()
            // Certains moteurs ne répondent pas après stopListening : on n'attend pas indéfiniment.
            after(FINISH_TIMEOUT_MS) { endWithText() }
        }

        override fun onResults(results: Bundle?) {
            val said = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            val segment = said.ifEmpty { partial }
            partial = ""
            if (segment.isNotBlank()) {
                segments += segment
                silentRounds = 0
                out.trySend(SpeechEvent.Partial(text()))
            }
            when {
                finishing -> endWithText()
                autoStop && segments.isNotEmpty() -> {
                    recognizer.startListening(intent)
                    after(patienceMs) { recognizer.cancel(); endWithText() }
                }
                else -> continueAfterSilence()
            }
        }

        private fun continueAfterSilence() {
            silentRounds++
            val limit = if (autoStop) 1 else MAX_SILENT_ROUNDS
            if (finishing || silentRounds >= limit) endWithText() else recognizer.startListening(intent)
        }

        override fun onPartialResults(results: Bundle?) {
            val said = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (said.isBlank()) return
            if (!finishing) timer?.cancel()
            partial = said
            out.trySend(SpeechEvent.Partial(text()))
        }

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (partial.isNotBlank()) { segments += partial; partial = "" }
                    if (autoStop && segments.isNotEmpty()) endWithText() else continueAfterSilence()
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> when {
                    finishing || segments.isNotEmpty() -> endWithText()
                    busyRetries++ < 2 -> after(400) { recognizer.cancel(); recognizer.startListening(intent) }
                    else -> end(SpeechEvent.Failed(false, "Le micro est occupé. Ferme les autres applications qui l'utilisent, puis réessaie."))
                }
                else -> if (text().isNotEmpty()) endWithText() else end(SpeechEvent.Failed(false, message(error)))
            }
        }

        override fun onRmsChanged(rmsdB: Float) {
            out.trySend(SpeechEvent.Level(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)))
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() {
            // L'élève reprend la parole pendant le délai de patience : on prolonge, sans attendre indéfiniment.
            if (autoStop && !finishing && segments.isNotEmpty()) after(RESUME_TIMEOUT_MS) { recognizer.cancel(); endWithText() }
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        fun release() {
            ended = true
            timer?.cancel()
            recognizer.cancel()
            recognizer.destroy()
        }
    }

    private fun message(error: Int) = when (error) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "La reconnaissance vocale a besoin d'Internet, ou du pack vocal « Anglais (Royaume-Uni) » hors ligne."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Autorise le micro pour parler avec le professeur."
        SpeechRecognizer.ERROR_AUDIO -> "Le micro ne répond pas. Vérifie qu'aucun appel n'est en cours."
        12, 13 -> "L'anglais britannique n'est pas installé dans la reconnaissance vocale de ton téléphone. Ajoute « Anglais (Royaume-Uni) » dans les réglages de Google."
        else -> "La reconnaissance vocale a échoué (code $error). Réessaie."
    }

    private companion object {
        const val FINISH_TIMEOUT_MS = 2500L
        const val RESUME_TIMEOUT_MS = 6000L
        const val MAX_SILENT_ROUNDS = 4
    }
}

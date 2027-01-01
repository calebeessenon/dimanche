package com.myenglishcoach.ai.domain

import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.Coach
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.voice.Accent
import com.myenglishcoach.ai.voice.Speaker
import com.myenglishcoach.ai.voice.SpeechEvent
import com.myenglishcoach.ai.voice.SpeechInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { PAUSED, SPEAKING, LISTENING, THINKING }

data class ConversationState(
    val phase: Phase = Phase.PAUSED,
    val messages: List<Message> = emptyList(),
    val partial: String = "",
    val level: Float = 0f,
    /** Consigne ou problème à afficher, en français. */
    val notice: String? = null,
    val needsSetup: Boolean = false,
    /** La dernière réponse de l'élève n'a pas encore reçu de réponse du professeur. */
    val canRetry: Boolean = false,
)

interface ConversationStore {
    suspend fun save(message: Message): Message
}

data class VoiceOptions(val handsFree: Boolean, val speakFrench: Boolean, val patienceMs: Long)

/**
 * Boucle vocale : le professeur parle, l'élève répond, le professeur corrige et relance.
 * Une seule tâche est active à la fois, donc toute action de l'élève interrompt proprement la précédente.
 */
class ConversationEngine(
    private val scope: CoroutineScope,
    private val coach: Coach,
    private val speaker: Speaker,
    private val speech: SpeechInput,
    private val store: ConversationStore,
    private val context: suspend () -> ConversationContext,
    private val options: () -> VoiceOptions,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(ConversationState())
    val state: StateFlow<ConversationState> = _state.asStateFlow()
    private var job: Job? = null

    /** Commence, ou reprend une conversation enregistrée. */
    fun open(history: List<Message>) {
        _state.value = ConversationState(messages = history)
        run {
            val last = history.lastOrNull()
            when {
                last == null || last.fromUser -> coachTurn()
                else -> { say(last.text); afterSpeaking() }
            }
        }
    }

    /** Bouton micro : interrompt le professeur, termine une réponse ou commence à parler. */
    fun onMic() {
        val s = _state.value
        when {
            s.phase == Phase.LISTENING -> speech.finish()
            s.phase == Phase.THINKING -> Unit
            s.canRetry || s.messages.isEmpty() -> retry()
            else -> run { listenTurn() }
        }
    }

    fun retry() = run { coachTurn() }

    fun submit(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.phase == Phase.THINKING || _state.value.canRetry) return
        run { userTurn(clean) }
    }

    fun repeat(message: Message, slowly: Boolean = false) = run {
        val text = if (!message.fromUser && message.corrected.isNotBlank() && slowly) message.corrected else message.text
        say(text, if (slowly) SLOW else null)
        pause()
    }

    fun pause() {
        job?.cancel()
        speaker.stop()
        _state.update { it.copy(phase = Phase.PAUSED, partial = "", level = 0f) }
    }

    private fun run(block: suspend () -> Unit) {
        job?.cancel()
        speaker.stop()
        _state.update { it.copy(notice = null, needsSetup = false, partial = "", level = 0f) }
        job = scope.launch { block() }
    }

    private suspend fun listenTurn() {
        val opts = options()
        _state.update { it.copy(phase = Phase.LISTENING, partial = "", notice = null) }
        var result: SpeechEvent? = null
        speech.listen(opts.handsFree, opts.patienceMs).collect { event ->
            when (event) {
                is SpeechEvent.Partial -> _state.update { it.copy(partial = event.text) }
                is SpeechEvent.Level -> _state.update { it.copy(level = event.value) }
                is SpeechEvent.Final, is SpeechEvent.Failed -> result = event
            }
        }
        _state.update { it.copy(level = 0f) }
        when (val r = result) {
            is SpeechEvent.Final -> userTurn(r.text)
            is SpeechEvent.Failed -> stopWith(
                if (r.silence) "Je ne t'ai pas entendu. Touche le micro quand tu es prêt à répondre." else r.message,
            )
            else -> stopWith("L'écoute s'est arrêtée. Touche le micro pour recommencer.")
        }
    }

    private suspend fun userTurn(text: String) {
        val id = _state.value.messages.firstOrNull()?.conversationId ?: 0
        val saved = store.save(Message(conversationId = id, fromUser = true, text = text, createdAt = clock()))
        _state.update { it.copy(messages = it.messages + saved, partial = "") }
        coachTurn()
    }

    private suspend fun coachTurn() {
        _state.update { it.copy(phase = Phase.THINKING, canRetry = false, notice = null) }
        val turn = try {
            coach.converse(context(), _state.value.messages)
        } catch (e: CancellationException) {
            _state.update { it.copy(canRetry = true) }
            throw e
        } catch (e: AiException) {
            _state.update { it.copy(phase = Phase.PAUSED, notice = e.message, needsSetup = e.needsSetup, canRetry = true) }
            return
        } catch (e: Exception) {
            _state.update { it.copy(phase = Phase.PAUSED, notice = "La réponse du professeur est illisible. Réessaie.", canRetry = true) }
            return
        }
        val saved = store.save(
            Message(
                conversationId = _state.value.messages.firstOrNull()?.conversationId ?: 0,
                fromUser = false,
                text = turn.reply,
                feedback = turn.feedback,
                corrected = if (turn.hasErrors) turn.corrected else "",
                explanationFr = if (turn.hasErrors) turn.explanationFr else "",
                replyFr = turn.replyFr,
                category = if (turn.hasErrors) turn.category else "none",
                hasErrors = turn.hasErrors,
                createdAt = clock(),
            ),
        )
        _state.update { it.copy(messages = it.messages + saved, phase = Phase.SPEAKING) }
        say(saved.feedback)
        if (saved.hasErrors) {
            say(saved.corrected)
            if (options().speakFrench) say(saved.explanationFr, accent = Accent.FRENCH)
        }
        say(saved.text)
        afterSpeaking()
    }

    private suspend fun say(text: String, speed: Float? = null, accent: Accent = Accent.BRITISH) {
        if (text.isBlank()) return
        _state.update { it.copy(phase = Phase.SPEAKING) }
        if (!speaker.speak(text, accent, speed) && accent == Accent.BRITISH) {
            _state.update { it.copy(notice = "La voix britannique n'a pas pu être lue. Vérifie-la dans Paramètres, rubrique Voix.") }
        }
    }

    private suspend fun afterSpeaking() {
        val notice = _state.value.notice
        if (options().handsFree && notice == null) listenTurn()
        else _state.update { it.copy(phase = Phase.PAUSED) }
    }

    private fun stopWith(message: String) {
        _state.update { it.copy(phase = Phase.PAUSED, partial = "", level = 0f, notice = message) }
    }

    private companion object {
        const val SLOW = 0.65f
    }
}

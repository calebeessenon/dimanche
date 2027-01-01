package com.myenglishcoach.ai

import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.domain.ConversationEngine
import com.myenglishcoach.ai.domain.ConversationStore
import com.myenglishcoach.ai.domain.Phase
import com.myenglishcoach.ai.domain.VoiceOptions
import com.myenglishcoach.ai.voice.SpeechEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationEngineTest {
    private val coach = FakeCoach(OPENING, CORRECTION)
    private val speaker = FakeSpeaker()
    private val saved = mutableListOf<Message>()
    private var handsFree = true
    private var french = true

    private fun TestScope.engine(speech: FakeSpeech) = ConversationEngine(
        backgroundScope, coach, speaker, speech,
        object : ConversationStore { override suspend fun save(message: Message) = message.copy(id = saved.size + 1L).also { saved += it } },
        { ConversationContext("", "A2", "", emptyList(), emptyList()) }, { VoiceOptions(handsFree, french, 1500) }, { 1 },
    )

    @Test fun `boucle complete parler ecouter corriger relancer`() = runTest {
        val speech = FakeSpeech(SpeechEvent.Final("I working in general services"))
        val e = engine(speech)
        e.open(emptyList()); runCurrent()
        // Le professeur salue, écoute, corrige en anglais, explique en français, dit la correction et relance.
        assertEquals(listOf(OPENING.reply, CORRECTION.feedback, CORRECTION.corrected, CORRECTION.explanationFr, CORRECTION.reply), speaker.said)
        assertEquals(listOf(false, true, false), saved.map { it.fromUser })
        assertEquals(Phase.LISTENING, e.state.value.phase)
        assertEquals(2, speech.listens)
        assertEquals("I working in general services", coach.histories.last().last().text)
    }

    @Test fun `interrompre le professeur lance l'ecoute`() = runTest {
        speaker.gate = CompletableDeferred()
        val speech = FakeSpeech()
        val e = engine(speech)
        e.open(emptyList()); runCurrent()
        assertEquals(Phase.SPEAKING, e.state.value.phase)
        e.onMic(); runCurrent()
        assertEquals(Phase.LISTENING, e.state.value.phase)
        assertEquals(1, speech.listens); assertTrue(speaker.stops >= 1)
    }

    @Test fun `mode manuel attend le bouton`() = runTest {
        handsFree = false
        val speech = FakeSpeech()
        val e = engine(speech)
        e.open(emptyList()); runCurrent()
        assertEquals(Phase.PAUSED, e.state.value.phase); assertEquals(0, speech.listens)
        e.onMic(); runCurrent()
        assertEquals(false, speech.lastAutoStop); assertEquals(Phase.LISTENING, e.state.value.phase)
    }

    @Test fun `panne reseau puis reprise sans perdre la reponse`() = runTest {
        val speech = FakeSpeech(SpeechEvent.Final("My answer"))
        val e = engine(speech)
        e.open(emptyList())
        coach.failure = null
        speaker.gate = CompletableDeferred(); runCurrent()
        coach.failure = AiException("Connexion impossible.")
        speaker.gate!!.complete(Unit); runCurrent()
        assertTrue(e.state.value.canRetry); assertEquals("Connexion impossible.", e.state.value.notice); assertEquals(Phase.PAUSED, e.state.value.phase)
        coach.failure = null
        e.retry(); runCurrent()
        assertEquals(1, saved.count { it.fromUser }); assertFalse(e.state.value.canRetry)
        assertEquals("My answer", coach.histories.last().last().text)
    }

    @Test fun `silence et panne de micro ne bouclent pas`() = runTest {
        val speech = FakeSpeech(SpeechEvent.Failed(true, ""))
        val e = engine(speech)
        e.open(emptyList()); runCurrent()
        assertEquals(1, speech.listens); assertEquals(Phase.PAUSED, e.state.value.phase); assertNotNull(e.state.value.notice)
    }

    @Test fun `reprise d'une conversation interrompue`() = runTest {
        val speech = FakeSpeech()
        val history = listOf(Message(id = 1, conversationId = 9, fromUser = false, text = "Where were we?", createdAt = 1))
        engine(speech).open(history); runCurrent()
        assertEquals(listOf("Where were we?"), speaker.said); assertEquals(0, coach.histories.size); assertEquals(1, speech.listens)
        // Si l'élève avait parlé en dernier, le professeur répond d'abord.
        engine(FakeSpeech()).open(history + Message(id = 2, conversationId = 9, fromUser = true, text = "At work", createdAt = 2)); runCurrent()
        assertEquals(1, coach.histories.size)
    }

    @Test fun `pause pendant la reflexion`() = runTest {
        coach.gate = CompletableDeferred()
        val e = engine(FakeSpeech())
        e.open(emptyList()); runCurrent()
        assertEquals(Phase.THINKING, e.state.value.phase)
        e.pause(); runCurrent()
        assertEquals(Phase.PAUSED, e.state.value.phase); assertTrue(e.state.value.canRetry); assertTrue(saved.isEmpty())
        coach.gate = null
        e.onMic(); runCurrent()
        assertEquals(1, saved.size)
    }

    @Test fun `explications francaises facultatives et repetition`() = runTest {
        french = false
        val e = engine(FakeSpeech(SpeechEvent.Final("x")))
        e.open(emptyList()); runCurrent()
        assertFalse(CORRECTION.explanationFr in speaker.said)
        speaker.said.clear()
        e.repeat(saved.last(), slowly = true); runCurrent()
        assertEquals(listOf(CORRECTION.corrected), speaker.said); assertEquals(Phase.PAUSED, e.state.value.phase)
    }

    @Test fun `voix absente signalee sans boucle`() = runTest {
        speaker.works = false
        val speech = FakeSpeech()
        val e = engine(speech)
        e.open(emptyList()); runCurrent()
        assertEquals(0, speech.listens); assertTrue(e.state.value.notice!!.contains("voix britannique"))
    }
}

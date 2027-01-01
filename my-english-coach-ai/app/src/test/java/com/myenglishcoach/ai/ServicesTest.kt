package com.myenglishcoach.ai

import androidx.test.core.app.ApplicationProvider
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.ClaudeClient
import com.myenglishcoach.ai.ai.ClaudeCoach
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.ai.backendEndpoint
import com.myenglishcoach.ai.data.AiMode
import com.myenglishcoach.ai.data.ClaudeModel
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.data.Secret
import com.myenglishcoach.ai.data.Settings
import com.myenglishcoach.ai.domain.Scenarios
import com.myenglishcoach.ai.voice.AzurePronunciation
import com.myenglishcoach.ai.voice.SpeechEvent
import com.myenglishcoach.ai.voice.WavRecorder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Requêtes réelles vers un serveur local : aucune API payante n'est appelée. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ServicesTest {
    private val server = MockWebServer()
    private var settings = Settings(level = "A2")
    private val secrets = MemorySecrets(Secret.CLAUDE_KEY to "sk-ant-test", Secret.BACKEND_TOKEN to "jeton", Secret.AZURE_KEY to "azure")
    private val context = ConversationContext("Awa", "A2", "brief", listOf("invoice"), emptyList())
    private val http = OkHttpClient()

    @Before fun start() = server.start()
    @After fun stop() = server.shutdown()

    private fun client() = ClaudeClient(http, secrets, { settings }, server.url("/v1/messages").toString())

    private val turnJson = """{"has_errors":true,"feedback_en":"Nice.","corrected_en":"I went.","explanation_fr":"Passé.","category":"tense","reply_en":"Where?","reply_fr":"Où ?"}"""
    private fun answer(text: String, stop: String = "end_turn", before: String = "") = MockResponse().setBody(
        """{"stop_reason":"$stop","content":[{"type":"thinking","thinking":""},$before{"type":"text","text":${buildJsonObject { put("t", text) }["t"]}}]}""",
    )

    @Test fun `requete directe conforme et reponse lue`() = runBlocking {
        server.enqueue(answer(turnJson))
        val history = listOf(
            Message(conversationId = 1, fromUser = false, text = "Hello?", createdAt = 1),
            Message(conversationId = 1, fromUser = true, text = "I have went", createdAt = 2),
        )
        val turn = ClaudeCoach(client()).converse(context, history)
        assertEquals("I went.", turn.corrected); assertTrue(turn.hasErrors)
        val r = server.takeRequest()
        assertEquals("sk-ant-test", r.getHeader("x-api-key")); assertNotNull(r.getHeader("anthropic-version"))
        val body = Json.parseToJsonElement(r.body.readUtf8()).jsonObject
        assertEquals(ClaudeModel.OPUS.id, body["model"]!!.jsonPrimitive.content)
        assertEquals("default", body["fallbacks"]!!.jsonPrimitive.content)
        assertEquals(listOf("user", "assistant", "user"), body["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        assertEquals("json_schema", body["output_config"]!!.jsonObject["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(body["system"]!!.jsonPrimitive.content.contains("invoice"))
    }

    @Test fun `Haiku sans bascule serveur`() = runBlocking {
        settings = settings.copy(model = ClaudeModel.HAIKU.id)
        server.enqueue(answer(turnJson))
        ClaudeCoach(client()).converse(context, emptyList())
        val r = server.takeRequest()
        assertNull(r.getHeader("anthropic-beta")); assertFalse(r.body.readUtf8().contains("fallbacks"))
    }

    @Test fun `backend avec jeton et sans cle Claude`() = runBlocking {
        settings = settings.copy(aiMode = AiMode.BACKEND, backendUrl = "http://localhost:${server.port}/")
        server.enqueue(answer(turnJson))
        ClaudeCoach(client()).converse(context, emptyList())
        val r = server.takeRequest()
        assertEquals("/v1/messages", r.path); assertEquals("Bearer jeton", r.getHeader("Authorization")); assertNull(r.getHeader("x-api-key"))
    }

    @Test fun `adresse de backend non chiffree refusee`() {
        assertNull(backendEndpoint("http://exemple.com", "v1/messages")); assertNull(backendEndpoint("exemple", "v1/messages"))
        assertEquals("https://exemple.com/v1/messages", backendEndpoint(" https://exemple.com/ ", "v1/messages").toString())
    }

    @Test fun `nouvel essai apres surcharge, reponse coupee ou bascule`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(529))
        server.enqueue(answer("{\"has_err", "max_tokens"))
        server.enqueue(answer(turnJson, before = """{"type":"text","text":"début abandonné"},{"type":"fallback"},"""))
        assertEquals("Where?", ClaudeCoach(client()).converse(context, emptyList()).reply)
        assertEquals(3, server.requestCount)
    }

    private fun failure(block: suspend () -> Unit): AiException = runBlocking {
        try { block() } catch (e: AiException) { return@runBlocking e }
        fail("aucune erreur"); throw AssertionError()
    }

    @Test fun `erreurs expliquees en francais`() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        assertTrue(failure { ClaudeCoach(client()).converse(context, emptyList()) }.needsSetup)
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"Your credit balance is too low"}}"""))
        assertTrue(failure { ClaudeCoach(client()).converse(context, emptyList()) }.message!!.contains("crédit"))
        server.enqueue(MockResponse().setBody("""{"stop_reason":"refusal","content":[]}"""))
        assertTrue(failure { ClaudeCoach(client()).converse(context, emptyList()) }.message!!.contains("Reformule"))
        assertEquals(3, server.requestCount)
        secrets.put(Secret.CLAUDE_KEY, null)
        assertTrue(failure { ClaudeCoach(client()).converse(context, emptyList()) }.needsSetup)
    }

    private fun azure() = AzurePronunciation(http, secrets, { settings }) { server.url("/").toString() }
    private fun wav() = File.createTempFile("son", ".wav").apply { writeBytes(WavRecorder.wav(ByteArray(3200))) }

    @Test fun `note phonetique lue dans les deux formats`() = runBlocking {
        settings = settings.copy(azureRegion = "westeurope")
        server.enqueue(MockResponse().setBody("""{"RecognitionStatus":"Success","NBest":[{"AccuracyScore":81.0,"FluencyScore":90.0,"CompletenessScore":100.0,"PronScore":85.6,"Words":[{"Word":"think","AccuracyScore":42.0,"ErrorType":"Mispronunciation"}]}]}"""))
        val r = azure().score(wav(), "think")
        assertEquals(86, r.overall); assertEquals(42, r.words.single().score); assertEquals("Mispronunciation", r.words.single().error)
        val sent = server.takeRequest()
        assertTrue(sent.path!!.contains("language=en-GB")); assertEquals("audio/wav; codecs=audio/pcm; samplerate=16000", sent.getHeader("Content-Type")); assertEquals("azure", sent.getHeader("Ocp-Apim-Subscription-Key")); assertNotNull(sent.getHeader("Pronunciation-Assessment"))
        server.enqueue(MockResponse().setBody("""{"NBest":[{"PronunciationAssessment":{"PronScore":70,"AccuracyScore":60},"Words":[{"Word":"a","PronunciationAssessment":{"AccuracyScore":60,"ErrorType":"None"}}]}]}"""))
        assertEquals(60, azure().score(wav(), "a").words.single().score)
        server.enqueue(MockResponse().setBody("""{"RecognitionStatus":"NoMatch"}"""))
        assertTrue(failure { azure().score(wav(), "a") }.message!!.contains("Aucune parole"))
    }

    @Test fun `phonetique par le backend`() = runBlocking {
        settings = settings.copy(aiMode = AiMode.BACKEND, backendUrl = "http://localhost:${server.port}", azureRegion = AzurePronunciation.BACKEND_REGION)
        server.enqueue(MockResponse().setBody("""{"NBest":[{"PronScore":70}]}"""))
        azure().score(wav(), "a")
        val r = server.takeRequest()
        assertEquals("/v1/pronunciation", r.path); assertNull(r.getHeader("Ocp-Apim-Subscription-Key")); assertEquals("Bearer jeton", r.getHeader("Authorization"))
    }

    @Test fun `entete WAV correct`() {
        val w = WavRecorder.wav(ByteArray(100))
        assertEquals(144, w.size); assertEquals("RIFF", String(w, 0, 4)); assertEquals("WAVE", String(w, 8, 4))
        assertEquals(16000, java.nio.ByteBuffer.wrap(w).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(24))
    }

    @Test fun `base de donnees, conversation notee et erreurs conservees`() = runTest {
        val app = fakeContainer(ApplicationProvider.getApplicationContext())
        val repo = app.learning
        val c = repo.startConversation(Scenarios.byId(Scenarios.FREE), "Libre", 3)
        val store = repo.conversationStore(c.id)
        repeat(4) { i ->
            store.save(Message(conversationId = 0, fromUser = true, text = "answer $i", createdAt = 1))
            store.save(Message(conversationId = 0, fromUser = false, text = "reply", corrected = "Right", explanationFr = "Pourquoi", category = "tense", hasErrors = i == 0, createdAt = 2))
        }
        repo.finishConversation(c.id, 120)
        val log = repo.dao.activities().first().single()
        assertEquals(75, log.score); assertEquals(3, log.day)
        assertEquals("answer 0", repo.dao.recentErrors(5).first().single().wrong)
        repo.saveAssessment(c.id, app.coach.assess("A2", emptyList()))
        assertEquals("B1", repo.assessment(repo.dao.conversation(c.id)!!)!!.level)
        repo.saveWriting(3, "t", "text", app.coach.correctWriting("A2", "t", "text"), 60)
        assertEquals(72, repo.correction(repo.dao.writings().first().single())!!.score)
        repo.dao.deleteConversation(c.id)
        assertTrue(repo.dao.messages(c.id).isEmpty())
    }
}

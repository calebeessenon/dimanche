package com.myenglishcoach.ai

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.data.LearnerError
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.domain.Scenarios
import com.myenglishcoach.ai.domain.routine
import com.myenglishcoach.ai.ui.AppRoot
import com.myenglishcoach.ai.voice.SpeechEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Galaxy A05 : 720 x 1600, soit environ 384 x 853 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class, qualifiers = "fr-w384dp-h853dp-xhdpi")
class UiTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<TestApp>()
    private val c get() = app.container

    @Before fun profile() {
        c.settings.update { it.copy(onboarded = true, name = "Awa", level = "A2", startDay = 1) }
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
    }

    private fun show(route: String?) = rule.setContent { AppRoot(c, route) }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir")!!).apply { mkdirs() }
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun seed() = runBlocking {
        val now = System.currentTimeMillis()
        (1..3).forEach { d -> routine(d, 60).forEach { c.learning.log(d, it.type, 700, 60 + d * 7) } }
        c.content.day(1).words.forEach { c.learning.recordWord(it, com.myenglishcoach.ai.domain.Recall.GOOD) }
        listOf("tense", "tense", "article").forEach { c.learning.dao.insert(LearnerError(category = it, wrong = "I am agree", right = "I agree", explanationFr = "Agree est un verbe.", at = now)) }
        c.learning.recordPronunciation("think", 64, false)
        val conv = c.learning.startConversation(Scenarios.byId(Scenarios.FREE), "Conversation libre", 1)
        val store = c.learning.conversationStore(conv.id)
        repeat(4) {
            store.save(Message(conversationId = 0, fromUser = false, text = OPENING.reply, replyFr = OPENING.replyFr, createdAt = now))
            store.save(Message(conversationId = 0, fromUser = true, text = "I working in general services", createdAt = now))
        }
        c.learning.saveAssessment(conv.id, c.coach.assess("A2", emptyList()))
        conv.id
    }

    @Test fun `chaque ecran s'ouvre`() {
        val id = seed()
        val routes = listOf(
            "welcome", "placement", "home", "day/1", "path", "stats", "talk", "practice", "grammar", "grammar/1/1", "vocab", "vocab/1", "review/1",
            "listening", "listening/1", "writing/1", "phonetics", "sound/${c.content.sounds.first().id}", "accents", "shadowing",
            "history", "history/$id", "evaluations", "weekeval/1", "dayeval/1", "settings",
        )
        var route by mutableStateOf(routes.first())
        rule.setContent { androidx.compose.runtime.key(route) { AppRoot(c, route) } }
        routes.forEach { r -> route = r; shot("clair_" + r.replace(Regex("[^a-z0-9]"), "_")) }
    }

    @Test @Config(qualifiers = "+night") fun `mode sombre`() {
        seed()
        var route by mutableStateOf("home")
        rule.setContent { androidx.compose.runtime.key(route) { AppRoot(c, route) } }
        listOf("home", "stats", "practice", "settings").forEach { route = it; shot("sombre_$it") }
    }

    @Test fun `conversation vocale de bout en bout`() {
        (c.coach as FakeCoach).queue.addAll(listOf(OPENING, CORRECTION))
        (c.speech as FakeSpeech).queue.add(SpeechEvent.Final("I working in general services"))
        show("call?scenario=free")
        rule.waitUntil(10_000) { rule.onAllNodesWithText(CORRECTION.reply).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(CORRECTION.corrected).assertExists()
        rule.onNodeWithText(CORRECTION.explanationFr).assertExists()
        shot("clair_call")
        assertEquals(3, runBlocking { c.learning.dao.messages(1) }.size)
    }

    @Test fun `reglages de la voix et du moteur phonetique`() {
        show("settings")
        rule.onNodeWithText("Installer ou gérer les voix").performScrollTo(); shot("clair_settings2")
        rule.onNodeWithText("Temps par jour").performScrollTo(); shot("clair_settings3")
        click("Masculine")
        assertEquals(com.myenglishcoach.ai.data.VoiceGender.MALE, c.settings.current.gender)
        rule.onNodeWithText("Clé API Claude").performScrollTo().performTextInput("mauvaise")
        rule.onAllNodesWithText("Enregistrer")[0].performScrollTo().performClick()
        rule.onNodeWithText("Une clé Claude commence par sk-ant-.").assertExists()
        assertEquals(null, c.secrets.get(com.myenglishcoach.ai.data.Secret.CLAUDE_KEY))
    }

    private fun click(text: String) { rule.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle() }

    @Test fun `lecon de grammaire terminee et enregistree`() {
        val g = c.content.grammarLesson(1)
        show("grammar/1/1")
        click("Faire les exercices")
        g.questions.forEachIndexed { i, q -> click(q.correct); click(if (i == g.questions.lastIndex) "Voir le résultat" else "Continuer") }
        rule.onNodeWithText("Ta réponse").performTextInput(g.translation.answers.first())
        click("Vérifier"); click("Continuer")
        rule.waitUntil(5000) { runBlocking { c.learning.dao.activities().first() }.isNotEmpty() }
        val log = runBlocking { c.learning.dao.activities().first() }.single()
        assertEquals(ActivityType.GRAMMAR, log.type); assertEquals(100, log.score)
    }

    @Test fun `vocabulaire du jour appris`() {
        show("vocab/1")
        click("Aller aux exercices")
        val words = c.content.day(1).words
        repeat(10) {
            val w = words.first { rule.onAllNodesWithText(it.fr).fetchSemanticsNodes().isNotEmpty() }
            if (rule.onAllNodesWithText("Ta réponse").fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText("Ta réponse").performTextInput(w.en); click("Vérifier")
            } else click(w.en)
            click("Continuer")
        }
        rule.onNodeWithText("100 %", useUnmergedTree = true)
        rule.waitUntil(5000) { runBlocking { c.learning.dao.cards().first() }.size == 10 }
    }

    @Test fun `texte corrige et conserve`() {
        show("writing/1")
        rule.onNodeWithText("Ton texte en anglais").performTextInput("I work here since three years")
        click("Faire corriger")
        rule.waitUntil(5000) { rule.onAllNodesWithText("Pourquoi").fetchSemanticsNodes().isNotEmpty() }
        shot("clair_correction")
        assertEquals(1, runBlocking { c.learning.dao.writings().first() }.size)
    }

    @Test fun `prononciation estimee puis mesuree`() {
        val target = c.content.sounds.first().words.first().first
        (c.speech as FakeSpeech).queue.add(SpeechEvent.Final("something else"))
        show("sound/${c.content.sounds.first().id}")
        click("Suis-je compris ?")
        rule.waitUntil(5000) { rule.onAllNodesWithText("Estimation").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(false, runBlocking { c.learning.dao.phoneticAttempts().first() }.single().measured)
        (c.pronunciation as FakeScorer).configured = true
        click("M'enregistrer")
        rule.waitUntil(5000) { rule.onAllNodesWithText("Mesure phonétique").fetchSemanticsNodes().isNotEmpty() }
        val last = runBlocking { c.learning.dao.phoneticAttempts().first() }.last()
        assertTrue(last.measured); assertEquals(target, last.target); assertEquals(78, last.score)
        rule.onNodeWithText("Mot par mot").performScrollTo()
        shot("clair_mesure")
    }
}

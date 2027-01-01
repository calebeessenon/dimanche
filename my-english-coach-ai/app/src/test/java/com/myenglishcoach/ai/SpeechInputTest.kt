package com.myenglishcoach.ai

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.myenglishcoach.ai.voice.AndroidSpeechInput
import com.myenglishcoach.ai.voice.SpeechEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.util.concurrent.TimeUnit

/** Module d'écoute réel, moteur de reconnaissance Android simulé. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SpeechInputTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val events = mutableListOf<SpeechEvent>()
    private val input = AndroidSpeechInput(context)
    private val main = shadowOf(Looper.getMainLooper())
    private val engine get() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

    @Before fun installEngine() {
        val name = ComponentName(context, "Moteur")
        shadowOf(context.packageManager).addServiceIfNotPresent(name)
        shadowOf(context.packageManager).addIntentFilterForService(name, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        android.provider.Settings.Secure.putString(context.contentResolver, "voice_recognition_service", name.flattenToString())
    }
    @After fun close() = scope.cancel()

    private fun words(text: String) = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
    private fun listen(auto: Boolean) { scope.launch { input.listen(auto, 1500).collect { events += it } }; main.idle() }
    private fun advance(ms: Long) = main.idleFor(ms, TimeUnit.MILLISECONDS)
    private val last get() = events.last { it !is SpeechEvent.Level }

    @Test fun `une hesitation ne coupe pas la phrase`() {
        listen(auto = true)
        engine.triggerOnPartialResults(words("yesterday I")); engine.triggerOnResults(words("yesterday I")); advance(800)
        assertTrue(events.none { it is SpeechEvent.Final })
        engine.triggerOnPartialResults(words("went to")); advance(3000)
        assertEquals(SpeechEvent.Partial("yesterday I went to"), last)
        engine.triggerOnResults(words("went to work")); advance(1600)
        assertEquals(SpeechEvent.Final("yesterday I went to work"), last)
    }

    @Test fun `silence complet signale une seule fois`() {
        listen(auto = true)
        engine.triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT); advance(5000)
        assertEquals(1, events.size); assertTrue((last as SpeechEvent.Failed).silence)
    }

    @Test fun `mode manuel attend le bouton puis termine meme si le moteur ne repond pas`() {
        listen(auto = false)
        engine.triggerOnResults(words("first part")); advance(20_000)
        assertTrue(events.none { it is SpeechEvent.Final })
        engine.triggerOnPartialResults(words("second part"))
        input.finish(); advance(3000)
        assertEquals(SpeechEvent.Final("first part second part"), last)
    }

    @Test fun `coupure reseau conserve ce qui a ete dit, sinon explique`() {
        listen(auto = true)
        engine.triggerOnPartialResults(words("I need help")); engine.triggerOnError(SpeechRecognizer.ERROR_NETWORK); advance(100)
        assertEquals(SpeechEvent.Final("I need help"), last)
        events.clear(); listen(auto = true)
        engine.triggerOnError(SpeechRecognizer.ERROR_NETWORK); advance(100)
        assertTrue((last as SpeechEvent.Failed).message.contains("Internet"))
    }
}

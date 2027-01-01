package com.myenglishcoach.ai

import android.app.Application
import com.myenglishcoach.ai.ai.ClaudeClient
import com.myenglishcoach.ai.ai.ClaudeCoach
import com.myenglishcoach.ai.ai.Coach
import com.myenglishcoach.ai.content.ContentRepository
import com.myenglishcoach.ai.data.AppDatabase
import com.myenglishcoach.ai.data.KeystoreSecretStore
import com.myenglishcoach.ai.data.LearningRepository
import com.myenglishcoach.ai.data.SecretStore
import com.myenglishcoach.ai.data.SettingsStore
import com.myenglishcoach.ai.voice.AndroidSpeaker
import com.myenglishcoach.ai.voice.AndroidSpeechInput
import com.myenglishcoach.ai.voice.AudioRouter
import com.myenglishcoach.ai.voice.AzurePronunciation
import com.myenglishcoach.ai.voice.PronunciationScorer
import com.myenglishcoach.ai.voice.Recorder
import com.myenglishcoach.ai.voice.Speaker
import com.myenglishcoach.ai.voice.SpeechInput
import com.myenglishcoach.ai.voice.WavRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Dépendances de l'application, assemblées à la main : plus léger qu'un framework d'injection. */
class AppContainer(
    val content: ContentRepository,
    val settings: SettingsStore,
    val secrets: SecretStore,
    val learning: LearningRepository,
    val coach: Coach,
    val aiReady: () -> Boolean,
    val speaker: Speaker,
    val speech: SpeechInput,
    val router: AudioRouter,
    val recorder: Recorder,
    val pronunciation: PronunciationScorer,
    val cacheDir: File,
    /** Pour les écritures qui doivent se terminer même si l'écran est fermé. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
)

open class CoachApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
    }

    protected open fun createContainer(): AppContainer {
        val settings = SettingsStore(this)
        val secrets = KeystoreSecretStore(this)
        val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).build()
        val claude = ClaudeClient(http, secrets, { settings.current })
        return AppContainer(
            content = ContentRepository(this),
            settings = settings,
            secrets = secrets,
            learning = LearningRepository(AppDatabase.create(this).dao()),
            coach = ClaudeCoach(claude),
            aiReady = claude::isConfigured,
            speaker = AndroidSpeaker(this) { settings.current }.also { it.start() },
            speech = AndroidSpeechInput(this),
            router = AudioRouter(this),
            recorder = WavRecorder(),
            pronunciation = AzurePronunciation(http, secrets, { settings.current }),
            cacheDir = cacheDir,
        )
    }
}

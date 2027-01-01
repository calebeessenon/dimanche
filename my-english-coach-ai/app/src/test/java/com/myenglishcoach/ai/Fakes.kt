package com.myenglishcoach.ai

import android.content.Context
import androidx.room.Room
import com.myenglishcoach.ai.ai.Coach
import com.myenglishcoach.ai.ai.CoachTurn
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.ai.OralAssessment
import com.myenglishcoach.ai.ai.WritingCorrection
import com.myenglishcoach.ai.ai.WritingIssue
import com.myenglishcoach.ai.content.ContentRepository
import com.myenglishcoach.ai.data.AppDatabase
import com.myenglishcoach.ai.data.LearningRepository
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.data.Secret
import com.myenglishcoach.ai.data.SecretStore
import com.myenglishcoach.ai.data.SettingsStore
import com.myenglishcoach.ai.data.VoiceGender
import com.myenglishcoach.ai.voice.Accent
import com.myenglishcoach.ai.voice.AudioRouter
import com.myenglishcoach.ai.voice.PronunciationResult
import com.myenglishcoach.ai.voice.PronunciationScorer
import com.myenglishcoach.ai.voice.Recorder
import com.myenglishcoach.ai.voice.Speaker
import com.myenglishcoach.ai.voice.SpeakerStatus
import com.myenglishcoach.ai.voice.SpeechEvent
import com.myenglishcoach.ai.voice.SpeechInput
import com.myenglishcoach.ai.voice.VoiceOption
import com.myenglishcoach.ai.voice.WordScore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import java.io.File

class MemorySecrets(vararg initial: Pair<Secret, String>) : SecretStore {
    private val map = mutableMapOf(*initial)
    override fun get(secret: Secret) = map[secret]
    override fun put(secret: Secret, value: String?) { if (value == null) map.remove(secret) else map[secret] = value }
}

val OPENING = CoachTurn(false, "", "", "", "none", "Hello! What do you do for a living?", "Bonjour ! Que fais-tu dans la vie ?")
val CORRECTION = CoachTurn(
    true, "Good try, I understood you.", "I work in general services.", "En anglais, « travailler » prend la forme simple après I.",
    "tense", "What is the busiest part of your day?", "Quel est le moment le plus chargé de ta journée ?",
)

class FakeCoach(vararg turns: CoachTurn) : Coach {
    val queue = ArrayDeque(turns.toList())
    val histories = mutableListOf<List<Message>>()
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun converse(context: ConversationContext, history: List<Message>): CoachTurn {
        histories += history
        gate?.await()
        failure?.let { throw it }
        return queue.removeFirstOrNull() ?: OPENING
    }

    override suspend fun correctWriting(level: String, task: String, text: String) = WritingCorrection(
        72, "B1", "I have been working here for three years.", "I've been here for three years now.",
        listOf(WritingIssue("I work here since three years", "I have been working here for three years", "Une action commencée dans le passé et qui continue demande le present perfect, et « for » pour une durée.", "tense")),
        "Entraîne-toi sur for et since.",
    )

    override suspend fun assess(level: String, history: List<Message>) =
        OralAssessment("B1", 58, 52, 64, "Tu développes tes réponses.", listOf("Le passé simple", "Les prépositions de temps"))
}

class FakeSpeaker : Speaker {
    val said = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null
    var works = true
    var stops = 0
    override val status = MutableStateFlow(SpeakerStatus.READY)
    override suspend fun speak(text: String, accent: Accent, speed: Float?, alternate: Boolean): Boolean {
        said += text
        gate?.await()
        return works
    }
    override fun stop() { stops++ }
    override fun voices() = listOf(VoiceOption("en-gb-x-gba", VoiceGender.FEMALE, false), VoiceOption("en-gb-x-gbb", VoiceGender.MALE, true))
    override suspend fun preview(voiceId: String) = Unit
}

class FakeSpeech(vararg answers: SpeechEvent) : SpeechInput {
    val queue = ArrayDeque(answers.toList())
    var listens = 0
    var lastAutoStop: Boolean? = null
    private var manual = CompletableDeferred<Unit>()
    override fun isAvailable() = true
    override fun listen(autoStop: Boolean, patienceMs: Long): Flow<SpeechEvent> = flow {
        listens++
        lastAutoStop = autoStop
        val next = queue.removeFirstOrNull()
        if (next == null) { manual = CompletableDeferred(); manual.await() } else emit(next)
    }
    override fun finish() { manual.complete(Unit) }
}

class FakeRecorder : Recorder {
    override suspend fun record(file: File, maxSeconds: Int, onLevel: (Float) -> Unit): Boolean { file.writeText("wav"); return true }
    override fun stop() = Unit
    override suspend fun play(file: File) = Unit
}

class FakeScorer(var configured: Boolean = false) : PronunciationScorer {
    override fun isConfigured() = configured
    override suspend fun score(wav: File, reference: String) = PronunciationResult(
        78, 74, 82, 100, reference.split(" ").mapIndexed { i, w -> WordScore(w.trim('.'), if (i == 1) 52 else 91, "None") },
    )
}

/** Mêmes écrans et même base que l'application, avec des services vocaux et une IA simulés. */
fun fakeContainer(context: Context, ready: Boolean = true, coach: FakeCoach = FakeCoach(), speech: FakeSpeech = FakeSpeech(), scorer: FakeScorer = FakeScorer()): AppContainer {
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    return AppContainer(
        ContentRepository(context), SettingsStore(context), MemorySecrets(), LearningRepository(db.dao()), coach, { ready },
        FakeSpeaker(), speech, AudioRouter(context), FakeRecorder(), scorer, context.cacheDir,
    )
}

class TestApp : CoachApp() {
    override fun createContainer() = fakeContainer(this)
}

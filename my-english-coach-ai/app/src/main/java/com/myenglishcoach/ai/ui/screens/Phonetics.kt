package com.myenglishcoach.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.domain.Comparison
import com.myenglishcoach.ai.domain.SoundAdvisor
import com.myenglishcoach.ai.domain.TextCompare
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.ListRow
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.MIC_DENIED
import com.myenglishcoach.ai.ui.Meter
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.PickChip
import com.myenglishcoach.ai.ui.Screen
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.SoftButton
import com.myenglishcoach.ai.ui.Stopwatch
import com.myenglishcoach.ai.ui.Tag
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.rememberMicAction
import com.myenglishcoach.ai.ui.rememberAudio
import com.myenglishcoach.ai.ui.theme.LocalExtra
import com.myenglishcoach.ai.voice.Accent
import com.myenglishcoach.ai.voice.PronunciationResult
import com.myenglishcoach.ai.voice.SpeechEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PhoneticsScreen(back: () -> Unit, go: (String) -> Unit) {
    val groups = LocalContainer.current.content.sounds.groupBy { it.group }
    Screen("Phonétique britannique", back) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Muted("Accent de référence : le britannique standard du sud de l'Angleterre (SSBE).") }
            groups.forEach { (name, sounds) ->
                item { SectionTitle(name) }
                items(sounds) { s -> ListRow(s.title, s.words.take(4).joinToString { it.first }, trailing = { Text(s.symbol, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }) { go("sound/${s.id}") } }
            }
        }
    }
}

enum class PracticeStep { IDLE, RECORDING, LISTENING, ANALYSING }

/** Enregistre, fait réécouter, puis note : mesure phonétique si le moteur est configuré, sinon estimation. */
class PronunciationViewModel(private val app: AppContainer) : ViewModel() {
    private val watch = Stopwatch()
    private val file = File(app.cacheDir, "prononciation.wav")
    private var job: Job? = null
    private var attempts = 0
    var step by mutableStateOf(PracticeStep.IDLE)
        private set
    var level by mutableFloatStateOf(0f)
        private set
    var hasRecording by mutableStateOf(false)
        private set
    var measured by mutableStateOf<PronunciationResult?>(null)
        private set
    var estimate by mutableStateOf<Comparison?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    val canMeasure: Boolean get() = app.pronunciation.isConfigured()

    fun reset() {
        job?.cancel()
        hasRecording = false
        clearResult()
    }

    private fun clearResult() { measured = null; estimate = null; message = null }

    private fun run(block: suspend () -> Unit) {
        job?.cancel()
        app.speaker.stop()
        job = viewModelScope.launch {
            try { block() } finally { step = PracticeStep.IDLE; level = 0f }
        }
    }

    fun record(target: String) = run {
        clearResult()
        hasRecording = false
        step = PracticeStep.RECORDING
        val ok = app.recorder.record(file) { level = it }
        if (!ok) { message = "Je n'ai rien entendu. Rapproche-toi du micro et recommence."; return@run }
        hasRecording = true
        attempts++
        if (!canMeasure) return@run
        step = PracticeStep.ANALYSING
        try {
            val r = app.pronunciation.score(file, target)
            measured = r
            app.learning.recordPronunciation(target, r.overall, measured = true)
        } catch (e: AiException) {
            message = e.message
        }
    }

    fun stopRecording() = app.recorder.stop()
    fun replay() = run { app.recorder.play(file) }

    fun checkUnderstood(target: String) = run {
        clearResult()
        step = PracticeStep.LISTENING
        app.speech.listen(autoStop = true, patienceMs = 900).collect { e ->
            when (e) {
                is SpeechEvent.Final -> {
                    attempts++
                    val c = TextCompare.compare(target, e.text)
                    estimate = c
                    message = "Le téléphone a compris : ${e.text}"
                    app.learning.recordPronunciation(target, c.percent, measured = false)
                }
                is SpeechEvent.Failed -> message = e.message
                is SpeechEvent.Level -> level = e.value
                is SpeechEvent.Partial -> Unit
            }
        }
    }

    override fun onCleared() {
        app.recorder.stop()
        file.delete()
        if (attempts == 0) return
        val seconds = watch.lap()
        app.appScope.launch { app.learning.log(0, ActivityType.PHONETICS, seconds) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordsFeedback(words: List<Pair<String, Boolean>>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    words.forEach { (w, ok) ->
        Text(
            w, style = MaterialTheme.typography.titleMedium,
            color = if (ok) LocalExtra.current.good else MaterialTheme.colorScheme.error,
            textDecoration = if (ok) null else TextDecoration.Underline,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PronunciationPractice(target: String, vm: PronunciationViewModel, go: (String) -> Unit) {
    var denied by rememberSaveable { mutableStateOf(false) }
    val withMic = rememberMicAction { denied = true }
    if (denied) Notice(MIC_DENIED)
    when (vm.step) {
        PracticeStep.RECORDING -> {
            Meter((vm.level * 100).toInt())
            BigButton("Terminer l'enregistrement", icon = Icons.Rounded.Stop) { vm.stopRecording() }
        }
        PracticeStep.LISTENING -> { Meter((vm.level * 100).toInt()); Text("Parle maintenant.") }
        PracticeStep.ANALYSING -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Text("Analyse des sons en cours") }
        PracticeStep.IDLE -> {
            BigButton(if (vm.hasRecording) "Recommencer" else "M'enregistrer", icon = Icons.Rounded.Mic) { withMic { denied = false; vm.record(target) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (vm.hasRecording) SoftButton("Me réécouter", icon = Icons.Rounded.PlayArrow) { vm.replay() }
                SoftButton("Suis-je compris ?", icon = Icons.Rounded.Hearing) { withMic { denied = false; vm.checkUnderstood(target) } }
            }
        }
    }
    vm.message?.let { Notice(it) }
    vm.measured?.let { Measured(it, go) }
    vm.estimate?.let { c ->
        Panel {
            Tag("Estimation")
            Text("${c.percent} % des mots compris", style = MaterialTheme.typography.headlineSmall)
            WordsFeedback(c.words.map { it.word to it.ok })
            Muted("Cela indique si l'on te comprend, pas la qualité de ton accent : la reconnaissance vocale corrige d'elle-même certaines erreurs de son.")
            Advice(c.words.filter { !it.ok }.map { it.word }, go)
        }
    }
    if (vm.hasRecording && !vm.canMeasure && vm.estimate == null) {
        Muted("Réécoute-toi, puis réécoute le modèle : compare la longueur des voyelles et la fin des mots. Pour une vraie note par son, active le moteur phonétique dans Paramètres.")
    }
}

@Composable
private fun Measured(r: PronunciationResult, go: (String) -> Unit) = Panel {
    Tag("Mesure phonétique", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    Text("${r.overall} sur 100", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
    listOf("Précision des sons" to r.accuracy, "Fluidité" to r.fluency, "Phrase complète" to r.completeness).forEach { (label, v) ->
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("$v") }
        Meter(v)
    }
    SectionTitle("Mot par mot")
    r.words.forEach { w ->
        Row {
            val note = when (w.error) { "Omission" -> " (oublié)"; "Insertion" -> " (ajouté)"; else -> "" }
            Text(w.word + note, Modifier.weight(1f), color = if (w.score >= GOOD_WORD) LocalExtra.current.good else MaterialTheme.colorScheme.error, textDecoration = if (w.score >= GOOD_WORD) null else TextDecoration.Underline)
            Text("${w.score}")
        }
    }
    Advice(r.words.filter { it.score < GOOD_WORD }.map { it.word }, go)
}

private const val GOOD_WORD = 75

@Composable
private fun Advice(missed: List<String>, go: (String) -> Unit) {
    val content = LocalContainer.current.content
    val tips = missed.mapNotNull { w -> SoundAdvisor.difficultSound(w, content.ipa(w))?.let { content.soundBySymbol(it) }?.let { w to it } }.distinctBy { it.second.id }.take(2)
    if (tips.isEmpty()) return
    SectionTitle("Son à vérifier en priorité")
    tips.forEach { (word, sound) ->
        Text("Dans « $word », le son ${sound.symbol} est souvent difficile pour un francophone.")
        Muted(sound.fix)
        SoftButton("Travailler ${sound.symbol}") { go("sound/${sound.id}") }
    }
}

@Composable
private fun Model(text: String, ipa: String?, onPlay: () -> Unit, onSlow: () -> Unit) = Panel {
    Text(text, style = MaterialTheme.typography.headlineSmall)
    if (ipa != null) Text("/$ipa/", color = MaterialTheme.colorScheme.primary)
    FlowButtons(onPlay, onSlow)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(id: String, back: () -> Unit, go: (String) -> Unit) {
    val content = LocalContainer.current.content
    val sound = content.sounds.firstOrNull { it.id == id } ?: return
    val vm = coachViewModel { PronunciationViewModel(it) }
    val audio = rememberAudio()
    val items = sound.words.map { it.first } + sound.sentences
    var selected by rememberSaveable { mutableIntStateOf(0) }
    ScrollScreen(sound.title, back) {
        Panel {
            Text(sound.symbol, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Text(sound.explanation)
            SectionTitle("Position de la bouche")
            Text(sound.position)
        }
        SectionTitle("Écoute, puis répète")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, text ->
                PickChip(i == selected, { selected = i; vm.reset(); audio.say(text) }, { Text(text) })
            }
        }
        val text = items[selected]
        Model(text, sound.words.getOrNull(selected)?.second, { audio.say(text) }, { audio.say(text, speed = 0.6f) })
        PronunciationPractice(text, vm, go)
        Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
            Text("Exercice correctif", style = MaterialTheme.typography.titleMedium)
            Text(sound.fix)
        }
    }
}

@Composable
fun AccentsScreen(back: () -> Unit) {
    val pairs = LocalContainer.current.content.accents
    val audio = rememberAudio()
    ScrollScreen("Britannique ou américain ?", back) {
        Muted("Écoute les deux, puis répète seulement la version britannique.")
        pairs.forEach { p ->
            Panel {
                Text(p.word, style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("/${p.british}/", color = MaterialTheme.colorScheme.primary)
                        SoftButton("Britannique", icon = Icons.AutoMirrored.Rounded.VolumeUp) { audio.say(p.word) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("/${p.american}/")
                        SoftButton("Américain") { audio.say(p.word, Accent.AMERICAN) }
                    }
                }
                Muted(p.note)
            }
        }
    }
}

@Composable
fun ShadowingScreen(back: () -> Unit, go: (String) -> Unit) {
    val content = LocalContainer.current.content
    val dashboard = coachViewModel { DashboardViewModel(it) }
    val vm = coachViewModel { PronunciationViewModel(it) }
    val audio = rememberAudio()
    val start = (dashboard.state.value?.summary?.currentDay ?: 1)
    var index by rememberSaveable { mutableIntStateOf((start - 1) * 3) }
    // Trois phrases d'exemple par jour de cours, du plus simple au plus avancé.
    val word = content.day(index / 3 + 1).words[(index % 3) * 3]
    ScrollScreen("Shadowing", back) {
        Muted("Écoute la phrase, puis répète-la aussitôt en copiant le rythme et la mélodie.")
        Model(word.example, null, { audio.say(word.example) }, { audio.say(word.example, speed = 0.65f) })
        PronunciationPractice(word.example, vm, go)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (index > 0) SoftButton("Précédente") { index--; vm.reset() }
            SoftButton("Phrase suivante") { index = (index + 1) % 270; vm.reset() }
        }
    }
}

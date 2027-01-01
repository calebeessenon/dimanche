package com.myenglishcoach.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.WritingCorrection
import com.myenglishcoach.ai.content.EvalItem
import com.myenglishcoach.ai.content.WeeklyEvaluation
import com.myenglishcoach.ai.content.Word
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.data.Writing
import com.myenglishcoach.ai.domain.Recall
import com.myenglishcoach.ai.domain.TextCompare
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.Choices
import com.myenglishcoach.ai.ui.ListRow
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.Meter
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.PickChip
import com.myenglishcoach.ai.ui.Quiz
import com.myenglishcoach.ai.ui.ScoreSummary
import com.myenglishcoach.ai.ui.Screen
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.SoftButton
import com.myenglishcoach.ai.ui.SpeakButton
import com.myenglishcoach.ai.ui.Stopwatch
import com.myenglishcoach.ai.ui.Tag
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.rememberAudio
import kotlinx.coroutines.launch

@Composable
fun PracticeScreen(go: (String) -> Unit) {
    val dashboard = coachViewModel { DashboardViewModel(it) }
    val s by dashboard.state.collectAsStateWithLifecycle()
    val day = s?.summary?.currentDay ?: 1
    val due = s?.due ?: 0
    ScrollScreen("Pratiquer") {
        ListRow("Phonétique britannique", "Les sons, un par un, avec enregistrement", Icons.Rounded.RecordVoiceOver) { go("phonetics") }
        ListRow("Shadowing", "Écoute et répète aussitôt", Icons.Rounded.Repeat) { go("shadowing") }
        ListRow("Britannique ou américain ?", "Compare les deux accents", Icons.Rounded.CompareArrows) { go("accents") }
        ListRow("Grammaire", "45 leçons avec exercices", Icons.AutoMirrored.Rounded.MenuBook) { go("grammar") }
        ListRow("Vocabulaire", "900 mots, classés par jour", Icons.Rounded.Translate) { go("vocab") }
        ListRow("Révision des mots", if (due > 0) "$due à revoir aujourd'hui" else "Rien à revoir pour l'instant", Icons.Rounded.Replay) { go("review/$day") }
        ListRow("Écoute", "90 dialogues et dictées", Icons.Rounded.Headphones) { go("listening") }
        ListRow("Écriture", "Textes, courriels, reformulation", Icons.Rounded.Edit) { go("writing/$day") }
        ListRow("Évaluations", "Tests de la semaine et de niveau", Icons.Rounded.Quiz) { go("evaluations") }
        ListRow("Historique", "Conversations et textes corrigés", Icons.Rounded.History) { go("history") }
    }
}

/** Enregistre le résultat d'une activité notée. */
class ScoredViewModel(private val app: AppContainer, private val day: Int, private val type: ActivityType, private val detail: String) : ViewModel() {
    private val watch = Stopwatch()
    var percent by mutableStateOf<Int?>(null)
        private set

    fun finish(correct: Int, total: Int) {
        val p = if (total == 0) 0 else correct * 100 / total
        percent = p
        viewModelScope.launch { app.learning.log(day, type, watch.lap(), p, detail) }
    }

    fun restart() { percent = null; watch.lap() }
}

@Composable
fun GrammarListScreen(back: () -> Unit, go: (String) -> Unit) {
    val lessons = LocalContainer.current.content.grammar
    Screen("Grammaire", back) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(lessons) { l -> ListRow(l.title, "Jours ${l.id * 2 - 1} et ${l.id * 2}", trailing = { Tag(l.level) }) { go("grammar/${l.id}/${l.id * 2 - 1}") } }
        }
    }
}

@Composable
fun GrammarLessonScreen(id: Int, day: Int, back: () -> Unit) {
    val lesson = LocalContainer.current.content.grammarLesson(id)
    val vm = coachViewModel { ScoredViewModel(it, day, ActivityType.GRAMMAR, lesson.title) }
    val audio = rememberAudio()
    // 0 : leçon, 1 : exercices, 2 : traduction
    var step by rememberSaveable { mutableIntStateOf(0) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    ScrollScreen(if (step == 0) "Grammaire" else lesson.title, back) {
        val percent = vm.percent
        when {
            percent != null -> ScoreSummary("Exercices terminés", percent, if (percent >= 80) "La règle est acquise. Réutilise-la dans ta prochaine conversation." else "Relis la leçon puis refais les exercices : la répétition fixe la règle.", back)
            step == 0 -> {
                Text(lesson.title, style = MaterialTheme.typography.headlineMedium)
                if (day % 2 == 0 && day == id * 2) Notice("Deuxième jour sur cette leçon : relis vite, puis refais les exercices sans regarder.")
                Panel { lesson.explanation.split("\n").forEach { Text(it) } }
                SectionTitle("Exemples")
                lesson.examples.forEach { e ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) { Text(e.en, style = MaterialTheme.typography.titleMedium); Muted(e.fr) }
                            SpeakButton("Écouter") { audio.say(e.en) }
                        }
                    }
                }
                BigButton("Faire les exercices") { step = 1 }
            }
            step == 1 -> Quiz(lesson.questions.map { EvalItem(emptyList(), it) }) { correct = it; step = 2 }
            else -> TypedAnswer("Traduis en anglais", lesson.translation.fr, lesson.translation.answers) { ok ->
                vm.finish(correct + if (ok) 1 else 0, lesson.questions.size + 1)
            }
        }
    }
}

@Composable
private fun TypedAnswer(instruction: String, prompt: String, answers: List<String>, label: String = "Ta réponse", onNext: (Boolean) -> Unit) {
    var text by rememberSaveable(prompt) { mutableStateOf("") }
    var checked by rememberSaveable(prompt) { mutableStateOf<Boolean?>(null) }
    fun check() { if (text.isNotBlank() && checked == null) checked = answers.any { TextCompare.same(it, text) } }
    Muted(instruction)
    Text(prompt, style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        text, { if (checked == null) text = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(label) }, readOnly = checked != null,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { check() }),
    )
    when (checked) {
        null -> {
            BigButton("Vérifier", enabled = text.isNotBlank()) { check() }
            SoftButton("Je ne sais pas") { checked = false }
        }
        true -> { Notice("C'est juste."); BigButton("Continuer") { onNext(true) } }
        false -> { Notice("Réponse attendue : ${answers.first()}", error = true); BigButton("Continuer") { onNext(false) } }
    }
}

// Vocabulaire

@Composable
fun VocabListScreen(back: () -> Unit, go: (String) -> Unit) {
    val days = LocalContainer.current.content.days
    Screen("Vocabulaire", back) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days) { d -> ListRow("Jour ${d.day} : ${d.title}", d.words.take(4).joinToString { it.en }) { go("vocab/${d.day}") } }
        }
    }
}

class VocabViewModel(private val app: AppContainer, private val day: Int) : ViewModel() {
    val words = app.content.day(day).words
    private val watch = Stopwatch()
    private var queue = words.shuffled()
    private val missed = mutableSetOf<String>()
    var learnIndex by mutableIntStateOf(0)
        private set
    var quiz by mutableStateOf<Word?>(null)
        private set
    var typed by mutableStateOf(false)
        private set
    var left by mutableIntStateOf(words.size)
        private set
    var percent by mutableStateOf<Int?>(null)
        private set

    fun nextCard() { if (learnIndex < words.lastIndex) learnIndex++ else startQuiz() }
    fun previousCard() { if (learnIndex > 0) learnIndex-- }
    fun startQuiz() { advance() }

    private fun advance() {
        left = queue.size
        typed = queue.size % 2 == 0
        quiz = queue.firstOrNull()
        if (quiz == null) {
            val p = (words.size - missed.size) * 100 / words.size
            percent = p
            viewModelScope.launch { app.learning.log(day, ActivityType.VOCAB, watch.lap(), p) }
        }
    }

    fun answer(ok: Boolean) {
        val word = queue.first()
        queue = queue.drop(1)
        if (ok) {
            // Un mot raté au moins une fois reviendra dès demain, comme un mot neuf.
            viewModelScope.launch { app.learning.recordWord(word, if (word.en in missed) Recall.HARD else Recall.GOOD) }
        } else {
            missed += word.en
            queue = queue + word
        }
        advance()
    }

    fun options(word: Word): List<String> =
        (words.filter { it.en != word.en }.shuffled().take(3).map { it.en } + word.en).shuffled()
}

@Composable
fun VocabScreen(day: Int, back: () -> Unit) {
    val vm = coachViewModel { VocabViewModel(it, day) }
    val audio = rememberAudio()
    ScrollScreen("Vocabulaire, jour $day", back) {
        val percent = vm.percent
        val word = vm.quiz
        if (percent != null) {
            ScoreSummary("${vm.words.size} mots étudiés", percent, "Réussis du premier coup. L'application te les fera revoir au bon moment, et le professeur les réutilisera.", back)
        } else if (word == null) {
            val w = vm.words[vm.learnIndex]
            Muted("Mot ${vm.learnIndex + 1} sur ${vm.words.size}")
            Meter((vm.learnIndex + 1) * 100 / vm.words.size)
            WordCard(w, onWord = { audio.say(w.en) }, onExample = { audio.say(w.example) })
            BigButton(if (vm.learnIndex == vm.words.lastIndex) "Passer aux exercices" else "Mot suivant") { vm.nextCard() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (vm.learnIndex > 0) SoftButton("Précédent") { vm.previousCard() }
                SoftButton("Aller aux exercices") { vm.startQuiz() }
            }
        } else {
            Muted("Encore ${vm.left} mot${if (vm.left > 1) "s" else ""}")
            androidx.compose.runtime.key(vm.left, word.en) {
                if (vm.typed) {
                    TypedAnswer("Écris le mot anglais", word.fr, listOf(word.en, word.en.removePrefix("to "))) { vm.answer(it) }
                } else {
                    val options = remember { vm.options(word) }
                    var picked by remember { mutableStateOf<String?>(null) }
                    Muted("Choisis la bonne traduction")
                    Text(word.fr, style = MaterialTheme.typography.headlineSmall)
                    Choices(options, word.en, picked) { picked = it; audio.say(word.en) }
                    if (picked != null) { Muted(word.example); BigButton("Continuer") { vm.answer(picked == word.en) } }
                }
            }
        }
    }
}

@Composable
private fun WordCard(w: Word, onWord: () -> Unit, onExample: () -> Unit) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(w.en, style = MaterialTheme.typography.headlineMedium)
            Text("/${w.ipa}/", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
        }
        SpeakButton("Écouter le mot", onWord)
    }
    Text(w.fr, style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(w.example, Modifier.weight(1f))
        SpeakButton("Écouter la phrase", onExample)
    }
}

class ReviewViewModel(private val app: AppContainer, private val day: Int) : ViewModel() {
    private val watch = Stopwatch()
    var cards by mutableStateOf<List<Word>?>(null)
        private set
    private var total = 0
    private val failed = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            cards = app.learning.dao.dueCards(app.learning.todayEpoch(), 30).mapNotNull { app.content.word(it.word) }
            total = cards!!.size
        }
    }

    var percent by mutableStateOf<Int?>(null)
        private set

    fun grade(recall: Recall) {
        val list = cards ?: return
        val word = list.first()
        cards = if (recall == Recall.AGAIN) { failed += word.en; list.drop(1) + word } else list.drop(1)
        viewModelScope.launch {
            app.learning.recordWord(word, recall)
            if (cards!!.isEmpty()) finish()
        }
    }

    /** Sans mot à revoir, relire la journée valide quand même la révision. */
    fun finish() {
        if (percent != null) return
        percent = if (total == 0) 100 else (total - failed.size) * 100 / total
        viewModelScope.launch { app.learning.log(day, ActivityType.REVIEW, watch.lap(), if (total == 0) null else percent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(day: Int, back: () -> Unit) {
    val vm = coachViewModel { ReviewViewModel(it, day) }
    val app = LocalContainer.current
    val audio = rememberAudio()
    ScrollScreen("Révision", back) {
        val cards = vm.cards ?: return@ScrollScreen
        val percent = vm.percent
        if (percent != null) {
            ScoreSummary("Révision terminée", percent, "Les mots difficiles reviendront plus vite que les autres.", back)
        } else if (cards.isEmpty()) {
            Notice("Aucun mot n'est prévu aujourd'hui. Relis les mots et la règle du jour, puis valide.")
            app.content.day(day).words.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(w.en, style = MaterialTheme.typography.titleMedium); Muted(w.fr) }
                    SpeakButton("Écouter") { audio.say(w.en) }
                }
            }
            BigButton("J'ai tout relu") { vm.finish() }
        } else {
            val w = cards.first()
            var shown by remember(w.en, cards.size) { mutableStateOf(false) }
            Muted("${cards.size} mot${if (cards.size > 1) "s" else ""} à revoir. Dis le mot à voix haute avant de regarder.")
            if (!shown) {
                Panel { Text(w.fr, style = MaterialTheme.typography.headlineMedium) }
                BigButton("Voir la réponse") { shown = true; audio.say(w.en) }
            } else {
                WordCard(w, onWord = { audio.say(w.en) }, onExample = { audio.say(w.example) })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Recall.entries.forEach { r -> SoftButton(r.label) { vm.grade(r) } }
                }
            }
        }
    }
}

// Écoute

@Composable
fun ListeningListScreen(back: () -> Unit, go: (String) -> Unit) {
    val days = LocalContainer.current.content.days
    Screen("Écoute", back) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(days) { d -> ListRow(d.listeningTitle, "Jour ${d.day}") { go("listening/${d.day}") } }
        }
    }
}

@Composable
fun ListeningScreen(day: Int, back: () -> Unit) {
    val plan = LocalContainer.current.content.day(day)
    val vm = coachViewModel { ScoredViewModel(it, day, ActivityType.LISTENING, plan.listeningTitle) }
    val audio = rememberAudio()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    val dictation = remember { plan.dialogue.minBy { kotlin.math.abs(it.text.length - 45) } }
    // D'un jour à l'autre, les rôles changent de voix.
    val swap = day % 2 == 0
    ScrollScreen("Écoute, jour $day", back) {
        val percent = vm.percent
        when {
            percent != null -> {
                ScoreSummary(plan.listeningTitle, percent, "Relis maintenant le texte en écoutant une dernière fois.", back)
                Transcript(plan.dialogue.map { it.text to it.second }) { audio.dialogue(plan.dialogue, swap = swap) }
            }
            step == 0 -> {
                Text(plan.listeningTitle, style = MaterialTheme.typography.headlineMedium)
                Text("Écoute deux fois sans chercher à tout comprendre. Le texte apparaîtra à la fin.")
                FlowButtons(onPlay = { audio.dialogue(plan.dialogue, swap = swap) }, onSlow = { audio.dialogue(plan.dialogue, 0.65f, swap) })
                BigButton("Répondre aux questions") { step = 1 }
            }
            step == 1 -> Quiz(plan.questions.map { EvalItem(plan.dialogue, it) }) { correct = it; step = 2 }
            else -> Dictation(dictation.text, play = { slow -> audio.dialogue(listOf(dictation), if (slow) 0.6f else null, swap) }) { ok ->
                vm.finish(correct + if (ok) 1 else 0, plan.questions.size + 1)
            }
        }
    }
}

@Composable
private fun Transcript(lines: List<Pair<String, Boolean>>, onPlay: () -> Unit) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Texte", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        SpeakButton("Écouter le dialogue", onPlay)
    }
    lines.forEach { (text, second) -> Text(text, fontWeight = if (second) FontWeight.Medium else null, modifier = Modifier.padding(start = if (second) 16.dp else 0.dp)) }
}

@Composable
private fun Dictation(sentence: String, play: (Boolean) -> Unit, onNext: (Boolean) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    Text("Dictée", style = MaterialTheme.typography.headlineSmall)
    Muted("Écris la phrase que tu entends.")
    FlowButtons({ play(false) }, { play(true) })
    OutlinedTextField(text, { if (!checked) text = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Ce que j'entends") }, readOnly = checked, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
    if (!checked) BigButton("Vérifier", enabled = text.isNotBlank()) { checked = true }
    else {
        val c = TextCompare.compare(sentence, text)
        WordsFeedback(c.words.map { it.word to it.ok })
        Muted("${c.percent} % de mots justes. Les mots soulignés manquaient ou étaient différents.")
        BigButton("Voir le résultat") { onNext(c.percent >= 80) }
    }
}

// Écriture

private data class WritingMode(val label: String, val task: (String) -> String)

private val writingModes = listOf(
    WritingMode("Tâche du jour") { it },
    WritingMode("Courriel") { "Écris un courriel professionnel complet : objet, formule d'appel, message, formule de politesse." },
    WritingMode("Message") { "Écris un message court et naturel à un ami ou à un collègue." },
    WritingMode("Reformuler") { "Colle une phrase qui te semble peu naturelle : le professeur la reformule." },
    WritingMode("Traduire") { "Pense à une phrase française utile pour toi, et écris ta traduction anglaise." },
    WritingMode("Libre") { "Écris ce que tu veux en anglais." },
)

class WritingViewModel(private val app: AppContainer, private val day: Int) : ViewModel() {
    private val watch = Stopwatch()
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<AiException?>(null)
        private set
    var result by mutableStateOf<WritingCorrection?>(null)
        private set
    var savedDraft by mutableStateOf(false)
        private set

    fun submit(task: String, text: String) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val c = app.coach.correctWriting(app.settings.current.level ?: "A1", task, text)
                app.learning.saveWriting(day, task, text, c, watch.lap())
                result = c
            } catch (e: AiException) {
                error = e
            } catch (e: kotlinx.serialization.SerializationException) {
                error = AiException("La correction reçue est illisible. Réessaie.")
            } finally {
                busy = false
            }
        }
    }

    fun saveDraft(task: String, text: String) {
        viewModelScope.launch { app.learning.saveWriting(day, task, text, null, watch.lap()); savedDraft = true }
    }

    fun again() { result = null; savedDraft = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingScreen(day: Int, back: () -> Unit, go: (String) -> Unit) {
    val app = LocalContainer.current
    val vm = coachViewModel { WritingViewModel(it, day) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }
    val task = writingModes[mode].task(app.content.day(day).writing)
    ScrollScreen("Écriture", back) {
        val result = vm.result
        if (result != null) {
            WritingResult(text, result)
            BigButton("Écrire un nouveau texte") { text = ""; vm.again() }
            SoftButton("Corriger et renvoyer ce texte", Modifier.fillMaxWidth()) { vm.again() }
            return@ScrollScreen
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            writingModes.forEachIndexed { i, m -> PickChip(mode == i, { mode = i }, { Text(m.label) }) }
        }
        Text(task, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            text, { text = it.take(4000) }, Modifier.fillMaxWidth().heightIn(min = 200.dp), label = { Text("Ton texte en anglais") }, readOnly = vm.busy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Muted("${text.split(Regex("\\s+")).count { it.isNotBlank() }} mots")
        vm.error?.let { Notice(it.message.orEmpty(), error = true, action = if (it.needsSetup) "Ouvrir les paramètres" else null) { go("settings") } }
        if (vm.busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(); Text("Le professeur lit ton texte")
            }
        } else if (vm.savedDraft) {
            Notice("Texte enregistré dans l'historique. Tu pourras le faire corriger plus tard.")
        } else {
            if (app.aiReady()) BigButton("Faire corriger", enabled = text.trim().length >= 3) { vm.submit(task, text.trim()) }
            else Notice("La correction a besoin du professeur IA et d'Internet.", action = "Configurer le professeur") { go("settings") }
            SoftButton("Enregistrer sans correction", Modifier.fillMaxWidth(), enabled = text.trim().length >= 3) { vm.saveDraft(task, text.trim()) }
        }
    }
}

@Composable
fun WritingResult(original: String, r: WritingCorrection) {
    val audio = rememberAudio()
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${r.score} %", Modifier.weight(1f), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Tag("Niveau montré : ${r.level}")
        }
        Meter(r.score)
        Text(r.adviceFr)
    }
    Panel { SectionTitle("Ton texte"); Muted(original) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) { SectionTitle("Version corrigée", Modifier.weight(1f)); SpeakButton("Écouter") { audio.say(r.corrected) } }
        Text(r.corrected)
    }
    if (r.issues.isNotEmpty()) Panel {
        SectionTitle("Pourquoi")
        r.issues.forEach { i ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(i.wrong, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Text(i.right, style = MaterialTheme.typography.titleSmall)
                Muted(i.explanationFr)
            }
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) { SectionTitle("Comme un Britannique", Modifier.weight(1f)); SpeakButton("Écouter") { audio.say(r.natural) } }
        Text(r.natural)
    }
}

// Évaluations

@Composable
fun EvaluationsScreen(back: () -> Unit, go: (String) -> Unit) {
    ScrollScreen("Évaluations", back) {
        ListRow("Test de niveau", "Du A1 au C2. À refaire aux jours 30, 60 et 90.", Icons.Rounded.Quiz) { go("placement") }
        Notice("Pour évaluer ton oral, ouvre une conversation dans l'historique et demande le bilan du professeur.", action = "Voir l'historique") { go("history") }
        SectionTitle("Tests de la semaine")
        (1..WeeklyEvaluation.WEEKS).forEach { w ->
            val d = WeeklyEvaluation.daysOf(w)
            ListRow("Semaine $w", "Jours ${d.first} à ${d.last}") { go("weekeval/$w") }
        }
    }
}

@Composable
fun WeekEvaluationScreen(week: Int, back: () -> Unit) {
    val content = LocalContainer.current.content
    EvaluationRun("Semaine $week", remember { WeeklyEvaluation.build(content, week) }, WeeklyEvaluation.daysOf(week).last, "Semaine $week", back)
}

@Composable
fun DayEvaluationScreen(day: Int, back: () -> Unit) {
    val content = LocalContainer.current.content
    EvaluationRun("Évaluation du jour $day", remember { WeeklyEvaluation.buildDay(content, day) }, day, "Jour $day", back)
}

@Composable
private fun EvaluationRun(title: String, items: List<EvalItem>, day: Int, detail: String, back: () -> Unit) {
    val vm = coachViewModel { ScoredViewModel(it, day, ActivityType.EVALUATION, detail) }
    ScrollScreen(title, back) {
        val p = vm.percent
        if (p == null) Quiz(items) { vm.finish(it, items.size) }
        else ScoreSummary("Résultat", p, if (p >= 75) "Solide. Tu peux continuer." else "Revois les points manqués avant d'avancer.", back)
    }
}

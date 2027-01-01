package com.myenglishcoach.ai.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.ai.ERROR_CATEGORIES
import com.myenglishcoach.ai.data.Message
import com.myenglishcoach.ai.domain.ConversationEngine
import com.myenglishcoach.ai.domain.ConversationState
import com.myenglishcoach.ai.domain.Phase
import com.myenglishcoach.ai.domain.Scenario
import com.myenglishcoach.ai.domain.Scenarios
import com.myenglishcoach.ai.domain.VoiceOptions
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.ListRow
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.MIC_DENIED
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Screen
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.Stopwatch
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.rememberMicAction
import com.myenglishcoach.ai.ui.theme.LocalExtra
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun TalkScreen(go: (String) -> Unit) {
    val app = LocalContainer.current
    ScrollScreen("Parler") {
        if (!app.aiReady()) Notice("La conversation a besoin d'Internet et d'une clé IA. L'ajouter prend deux minutes.", action = "Configurer le professeur") { go("settings") }
        BigButton("Conversation libre", icon = Icons.Rounded.Mic) { go("call?scenario=free") }
        SectionTitle("Au travail")
        Scenarios.all.filter { it.work }.forEach { ScenarioRow(it, go) }
        SectionTitle("Vie quotidienne")
        Scenarios.all.filter { !it.work && it.id != Scenarios.FREE }.forEach { ScenarioRow(it, go) }
    }
}

@Composable
private fun ScenarioRow(s: Scenario, go: (String) -> Unit) =
    ListRow(s.title, s.roleFr, if (s.work) Icons.Rounded.Work else Icons.Rounded.Chat) { go("call?scenario=${s.id}") }

class ConversationViewModel(
    private val app: AppContainer,
    private val scenarioId: String,
    private val requestedDay: Int,
    private val resumeId: Long,
) : ViewModel() {
    private val watch = Stopwatch()
    private var conversationId = 0L
    private var loggedMessages = 0
    private var engine: ConversationEngine? = null
    private var context: ConversationContext? = null
    val title = MutableStateFlow("")
    val brief = MutableStateFlow("")
    val state = MutableStateFlow(ConversationState(phase = Phase.THINKING))
    private val routeNotice = MutableStateFlow<String?>(null)
    val audioNotice = routeNotice

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val dao = app.learning.dao
        val resumed = if (resumeId > 0) dao.conversation(resumeId) else null
        val id = resumed?.scenarioId ?: scenarioId
        val day = resumed?.day ?: requestedDay.takeIf { it > 0 } ?: currentDay()
        val scenario = if (id == Scenarios.DAY) dayScenario(day) else Scenarios.byId(id)
        val conversation = resumed ?: app.learning.startConversation(scenario, scenario.title, day)
        conversationId = conversation.id
        title.value = scenario.title
        brief.value = scenario.roleFr
        routeNotice.value = app.router.apply(app.settings.current.audioRoute)
        val history = dao.messages(conversationId)
        loggedMessages = history.size
        val e = ConversationEngine(
            viewModelScope, app.coach, app.speaker, app.speech, app.learning.conversationStore(conversationId),
            context = { context ?: buildContext(scenario, day).also { context = it } },
            options = { app.settings.current.let { VoiceOptions(it.handsFree, it.speakFrench, it.patienceMs.toLong()) } },
        )
        engine = e
        viewModelScope.launch { e.state.collect { state.value = it } }
        e.open(history)
    }

    /** Calculé une seule fois : une consigne stable permet à l'API de réutiliser son cache. */
    private suspend fun buildContext(scenario: Scenario, day: Int): ConversationContext {
        val s = app.settings.current
        val dao = app.learning.dao
        val today = app.content.day(day).words.map { it.en }.shuffled().take(4)
        return ConversationContext(
            s.name, s.level ?: "A1", scenario.brief,
            (today + dao.wordsToReuse(6)).distinct().map { it.removePrefix("to ") },
            dao.errorCounts().first().take(3).mapNotNull { ERROR_CATEGORIES[it.category] },
        )
    }

    private suspend fun currentDay(): Int {
        val s = app.settings.current
        val logs = app.learning.dao.activities().first()
        return com.myenglishcoach.ai.domain.Progress.summarize(logs, emptyList(), 0, s.startDay, s.minutesPerDay, app.learning.todayDate()).currentDay
    }

    private fun dayScenario(day: Int): Scenario {
        val plan = app.content.day(day)
        return Scenario(
            Scenarios.DAY, "Jour $day : ${plan.title}", plan.speaking,
            "Today's lesson is \"${plan.title}\" (day $day of 90). Goal, in French: ${plan.objective} Task given to the learner, in French: ${plan.speaking} Lead this activity in English. If it involves a role play, take the other role.",
            plan.phase == 3,
        )
    }

    fun mic() = engine?.onMic()
    fun retry() = engine?.retry()
    fun pause() = engine?.pause()
    fun submit(text: String) = engine?.submit(text)
    fun repeat(m: Message, slowly: Boolean) = engine?.repeat(m, slowly)
    fun repeatLast() = state.value.messages.lastOrNull { !it.fromUser }?.let { engine?.repeat(it) }
    fun applyRoute() { routeNotice.value = app.router.apply(app.settings.current.audioRoute) }

    /** Appelé aussi quand l'application passe en arrière-plan, pour ne rien perdre si Android la ferme. */
    fun suspendAndSave() {
        engine?.pause()
        val messages = state.value.messages
        if (conversationId == 0L || messages.size <= loggedMessages) return
        if (messages.drop(loggedMessages).none { it.fromUser }) return
        loggedMessages = messages.size
        val id = conversationId
        val seconds = watch.lap()
        app.appScope.launch { app.learning.finishConversation(id, seconds) }
    }

    override fun onCleared() {
        suspendAndSave()
        app.router.release()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(scenarioId: String, day: Int, resumeId: Long, back: () -> Unit, go: (String) -> Unit) {
    val app = LocalContainer.current
    if (!app.aiReady()) {
        ScrollScreen("Conversation", back) {
            Notice("Pour parler avec le professeur, ajoute ta clé API Claude ou l'adresse de ton backend dans Paramètres.", action = "Ouvrir les paramètres") { go("settings") }
        }
        return
    }
    val vm = coachViewModel { ConversationViewModel(it, scenarioId, day, resumeId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val brief by vm.brief.collectAsStateWithLifecycle()
    val audioNotice by vm.audioNotice.collectAsStateWithLifecycle()
    var typing by rememberSaveable { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    val withMic = rememberMicAction { micDenied = true; typing = true }
    val list = rememberLazyListState()

    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(Unit) { withMic { micDenied = false } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.suspendAndSave() }
    BackHandler { back() }
    val rows = state.messages.size + if (state.partial.isNotBlank()) 1 else 0
    LaunchedEffect(rows, state.partial.length / 40) { if (rows > 0) list.animateScrollToItem(rows) }

    Screen(
        title, back,
        actions = { IconButton({ showOptions = true }) { Icon(Icons.Rounded.Tune, "Réglages de la voix") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            LazyColumn(
                Modifier.weight(1f).widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 16.dp),
                state = list, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Muted(brief, Modifier.padding(vertical = 4.dp)) }
                items(state.messages, key = { it.id }) { m ->
                    if (m.fromUser) LearnerBubble(m.text) else CoachBubble(m, onRepeat = { vm.repeat(m, false) }, onSlow = { vm.repeat(m, true) })
                }
                if (state.partial.isNotBlank()) item { LearnerBubble(state.partial, live = true) }
            }
            Column(Modifier.widthIn(max = 620.dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                audioNotice?.let { Notice(it) }
                if (micDenied) Notice(MIC_DENIED)
                state.notice?.let {
                    when {
                        state.needsSetup -> Notice(it, error = true, action = "Ouvrir les paramètres") { go("settings") }
                        state.canRetry -> Notice(it, error = true, action = "Réessayer") { vm.retry() }
                        else -> Notice(it)
                    }
                }
            }
            if (typing) TypeBar(enabled = state.phase != Phase.THINKING && !state.canRetry, onSend = { vm.submit(it) }, onMic = { typing = false })
            else CallControls(state, onMic = { withMic { micDenied = false; vm.mic() } }, onRepeat = { vm.repeatLast() }, onType = { vm.pause(); typing = true }, onPause = { vm.pause() })
        }
    }
    if (showOptions) ModalBottomSheet({ showOptions = false }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            VoiceQuickSettings(onRouteChanged = { vm.applyRoute() })
        }
    }
}

@Composable
private fun LearnerBubble(text: String, live: Boolean = false) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (live) .75f else 1f), contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp), modifier = Modifier.padding(start = 40.dp),
        ) { Text(text + if (live) " …" else "", Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachBubble(m: Message, onRepeat: () -> Unit, onSlow: () -> Unit) {
    var translated by rememberSaveable(m.id) { mutableStateOf(false) }
    Column(Modifier.padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (m.feedback.isNotBlank() && !m.hasErrors) Text(m.feedback, color = LocalExtra.current.good, style = MaterialTheme.typography.titleSmall)
        if (m.hasErrors) Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(m.feedback, style = MaterialTheme.typography.bodyMedium)
                Text("Dis plutôt", style = MaterialTheme.typography.labelMedium)
                Text(m.corrected, style = MaterialTheme.typography.titleMedium)
                Text(m.explanationFr, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)) {
                Text(m.text, style = MaterialTheme.typography.bodyLarge)
                if (translated) Muted(m.replyFr, Modifier.padding(top = 6.dp))
                FlowRow(verticalArrangement = Arrangement.Center) {
                    IconButton(onRepeat) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Réécouter") }
                    IconButton(onSlow) { Icon(Icons.Rounded.SlowMotionVideo, if (m.hasErrors) "Écouter la correction lentement" else "Réécouter lentement") }
                    if (m.replyFr.isNotBlank()) TextButton({ translated = !translated }) { Text(if (translated) "Masquer" else "Traduire") }
                }
            }
        }
    }
}

@Composable
private fun CallControls(state: ConversationState, onMic: () -> Unit, onRepeat: () -> Unit, onType: () -> Unit, onPause: () -> Unit) {
    val listening = state.phase == Phase.LISTENING
    val pulse by animateFloatAsState(if (listening) 1f + state.level * .35f else 1f, label = "niveau")
    val label = when (state.phase) {
        Phase.LISTENING -> "Je t'écoute. Touche pour terminer."
        Phase.SPEAKING -> "Touche le micro pour m'interrompre."
        Phase.THINKING -> "Le professeur réfléchit"
        Phase.PAUSED -> if (state.canRetry) "En attente" else "Touche le micro pour répondre."
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onRepeat, Modifier.size(52.dp), enabled = state.messages.isNotEmpty() && state.phase != Phase.THINKING) { Icon(Icons.Rounded.Replay, "Répéter la dernière phrase") }
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(78.dp).scale(pulse).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .22f)))
                Surface(
                    onClick = onMic, enabled = state.phase != Phase.THINKING, shape = CircleShape,
                    color = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(74.dp).semantics { contentDescription = if (listening) "Terminer ma réponse" else "Parler" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.phase == Phase.THINKING) CircularProgressIndicator(Modifier.size(30.dp), color = MaterialTheme.colorScheme.onPrimary)
                        else Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(34.dp))
                    }
                }
            }
            if (state.phase == Phase.PAUSED) IconButton(onType, Modifier.size(52.dp)) { Icon(Icons.Rounded.Keyboard, "Écrire ma réponse") }
            else IconButton(onPause, Modifier.size(52.dp), enabled = state.phase != Phase.THINKING) { Icon(Icons.Rounded.Pause, "Mettre en pause") }
        }
    }
}

@Composable
private fun TypeBar(enabled: Boolean, onSend: (String) -> Unit, onMic: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() { if (enabled && text.isNotBlank()) { onSend(text); text = "" } }
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onMic) { Icon(Icons.Rounded.Mic, "Revenir au micro") }
        OutlinedTextField(
            text, { text = it.take(600) }, Modifier.weight(1f), placeholder = { Text("Ta réponse en anglais") }, maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
        )
        IconButton(::send, enabled = enabled && text.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Envoyer") }
    }
}

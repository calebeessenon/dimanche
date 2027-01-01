package com.myenglishcoach.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.domain.PlacementResult
import com.myenglishcoach.ai.domain.PlacementTest
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.Choices
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.Meter
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.PickChip
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.SoftButton
import com.myenglishcoach.ai.ui.Stopwatch
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.rememberAudio
import kotlinx.coroutines.launch
import kotlin.random.Random

private val DeepGreen = Color(0xFF0E3B32)

@Composable
fun WelcomeScreen(onDone: (takeTest: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == 0) Welcome { step = 1 } else Profile(onDone)
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().background(DeepGreen).safeDrawingPadding().padding(24.dp)) {
        Column(Modifier.align(Alignment.CenterStart).widthIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            Icon(Icons.Rounded.GraphicEq, null, Modifier.size(56.dp), tint = Color(0xFF9FE3CC))
            Spacer(Modifier.height(20.dp))
            Text("My English\nCoach AI", style = MaterialTheme.typography.displaySmall, color = Color.White)
            Spacer(Modifier.height(14.dp))
            Text(
                "Un professeur d'anglais britannique à qui tu parles vraiment. Il t'écoute, te corrige et t'explique en français, chaque jour pendant 90 jours.",
                style = MaterialTheme.typography.bodyLarge, color = Color(0xFFD5E8E1),
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onStart, Modifier.fillMaxWidth().height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepGreen),
            ) { Text("Commencer") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Profile(onDone: (Boolean) -> Unit) {
    val settings = LocalContainer.current.settings
    var name by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    fun save() = settings.update {
        it.copy(onboarded = true, name = name.trim(), minutesPerDay = minutes, level = it.level ?: "A1")
    }
    ScrollScreen("Ton profil") {
        Muted("Ton profil reste sur ce téléphone. Aucun compte n'est nécessaire.")
        OutlinedTextField(
            name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Ton prénom") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        SectionTitle("Temps par jour")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 75, 90).forEach { m ->
                PickChip(minutes == m, { minutes = m }, { Text("$m min") })
            }
        }
        Muted("Tu pourras changer cette durée à tout moment.")
        Spacer(Modifier.height(4.dp))
        Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
            Text("Test de niveau, environ 8 minutes", style = MaterialTheme.typography.titleMedium)
            Text("Il place ton point de départ dans le programme. Mets le son pour les questions d'écoute.", style = MaterialTheme.typography.bodyMedium)
        }
        BigButton("Passer le test de niveau") { save(); onDone(true) }
        TextButton({ save(); onDone(false) }, Modifier.fillMaxWidth()) { Text("Commencer au jour 1 sans test") }
    }
}

class PlacementViewModel(private val app: AppContainer) : ViewModel() {
    val test = PlacementTest(app.content.placement)
    private val watch = Stopwatch()
    var version by mutableIntStateOf(0)
        private set
    var picked by mutableStateOf<String?>(null)
        private set
    var result by mutableStateOf<PlacementResult?>(null)
        private set

    fun pick(option: String) { picked = option }

    fun next() {
        val q = test.current ?: return
        test.answer(picked == q.choice.correct)
        picked = null
        version++
        if (test.finished) {
            val r = test.result()
            result = r
            viewModelScope.launch {
                app.learning.log(0, ActivityType.PLACEMENT, watch.lap(), r.correct * 100 / test.total, r.level)
            }
        }
    }

    fun apply(startDay: Int) {
        val r = result ?: return
        app.settings.update { it.copy(level = r.level, startDay = startDay) }
    }
}

@Composable
fun PlacementScreen(first: Boolean, onExit: () -> Unit) {
    val vm = coachViewModel { PlacementViewModel(it) }
    val audio = rememberAudio()
    val result = vm.result
    ScrollScreen("Test de niveau", onBack = if (first) null else onExit) {
        if (result != null) {
            PlacementOutcome(result, first) { day -> if (day != null) vm.apply(day); onExit() }
            return@ScrollScreen
        }
        vm.version
        val q = vm.test.current ?: return@ScrollScreen
        val options = remember(vm.version) { (q.choice.wrong + q.choice.correct).shuffled(Random(vm.version)) }
        Muted("Question ${vm.test.answeredCount + 1}. Le test s'arrête quand les questions deviennent trop difficiles.")
        Meter(vm.test.answeredCount * 100 / vm.test.total)
        if (q.listen != null) {
            FlowButtons(
                onPlay = { audio.say(q.listen, speed = 0.95f) },
                onSlow = { audio.say(q.listen, speed = 0.7f) },
            )
        }
        Text(q.choice.question.replace("___", "______"), style = MaterialTheme.typography.headlineSmall)
        Choices(options, q.choice.correct, vm.picked, vm::pick)
        if (vm.picked != null) BigButton("Continuer") { audio.stop(); vm.next() }
        else TextButton({ vm.pick("") }) { Text("Je ne sais pas") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowButtons(onPlay: () -> Unit, onSlow: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton("Écouter", icon = Icons.AutoMirrored.Rounded.VolumeUp, onClick = onPlay)
        SoftButton("Lentement", icon = Icons.Rounded.SlowMotionVideo, onClick = onSlow)
    }
}

@Composable
private fun PlacementOutcome(r: PlacementResult, first: Boolean, onDone: (Int?) -> Unit) {
    Panel {
        Muted("Ton niveau estimé")
        Text(r.level, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text("${r.correct} bonnes réponses sur ${r.answered} questions posées.")
    }
    Notice("Ce test mesure la grammaire, le vocabulaire et l'écoute. L'oral et l'écrit se mesurent avec le professeur IA, dans Évaluations.")
    if (r.startDay == 1) {
        BigButton("Commencer au jour 1") { onDone(1) }
    } else {
        Text("Les premiers jours seraient trop faciles pour toi. Je te conseille de commencer au jour ${r.startDay}.")
        BigButton("Commencer au jour ${r.startDay}") { onDone(r.startDay) }
        TextButton({ onDone(1) }, Modifier.fillMaxWidth()) { Text("Tout reprendre depuis le jour 1") }
    }
    if (!first) TextButton({ onDone(null) }, Modifier.fillMaxWidth()) { Text("Garder mon parcours actuel") }
}

package com.myenglishcoach.ai.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.content.Line
import com.myenglishcoach.ai.ui.theme.LocalExtra
import com.myenglishcoach.ai.voice.Accent
import com.myenglishcoach.ai.voice.Speaker
import kotlinx.coroutines.launch

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer absent") }

@Composable
inline fun <reified T : ViewModel> coachViewModel(key: String? = null, crossinline create: (AppContainer) -> T): T {
    val container = LocalContainer.current
    return viewModel(key = key) { create(container) }
}

/** Temps réellement passé sur une activité. */
class Stopwatch(private val now: () -> Long = System::currentTimeMillis) {
    private var from = now()
    fun lap(): Int = ((now() - from) / 1000).toInt().also { from = now() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

@Composable
fun ScrollScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Screen(title, onBack, actions) { padding ->
    Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = color, contentColor = androidx.compose.material3.contentColorFor(color))
    val inner: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    if (onClick != null) Card(onClick, modifier.fillMaxWidth(), colors = colors, content = inner)
    else Card(modifier.fillMaxWidth(), colors = colors, content = inner)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) { ButtonLabel(text, icon) }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp), enabled = enabled,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) { ButtonLabel(text, icon) }
}

@Composable
private fun RowScope.ButtonLabel(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
    }
    Text(text)
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Muted(subtitle)
        }
        trailing()
    }
}

@Composable
fun Notice(text: String, error: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    val bg = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Info, null, Modifier.size(20.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            if (action != null) Button(onAction) { Text(action) }
        }
    }
}

/** Barre horizontale : la valeur est toujours écrite, jamais portée par la couleur seule. */
@Composable
fun Meter(percent: Int, modifier: Modifier = Modifier, height: Dp = 8.dp, track: Color = MaterialTheme.colorScheme.surfaceVariant, bar: Color = LocalExtra.current.bar) {
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)
            .semantics { contentDescription = "$percent pour cent" },
    ) {
        if (percent > 0) Box(Modifier.fillMaxWidth(percent.coerceIn(0, 100) / 100f).height(height).clip(CircleShape).background(bar))
    }
}

/** Lecture audio liée à l'écran : une nouvelle lecture remplace la précédente. */
class AudioPlayer(private val speaker: Speaker, private val scope: kotlinx.coroutines.CoroutineScope) {
    private var job: kotlinx.coroutines.Job? = null
    var playing by mutableStateOf(false)
        private set

    fun say(text: String, accent: Accent = Accent.BRITISH, speed: Float? = null) = run { speaker.speak(text, accent, speed) }

    fun dialogue(lines: List<Line>, speed: Float? = null, swap: Boolean = false) = run {
        for (line in lines) if (!speaker.speak(line.text, Accent.BRITISH, speed, alternate = line.second != swap)) break
    }

    fun run(block: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            playing = true
            try { block() } finally { playing = false }
        }
    }

    fun stop() {
        job?.cancel()
        speaker.stop()
    }
}

@Composable
fun rememberAudio(): AudioPlayer {
    val speaker = LocalContainer.current.speaker
    val scope = rememberCoroutineScope()
    val player = remember { AudioPlayer(speaker, scope) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { player.stop() } }
    return player
}

@Composable
fun SpeakButton(label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, Modifier.size(44.dp)) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, label) }
}

/** Liste de réponses avec correction immédiate. */
@Composable
fun Choices(options: List<String>, correct: String, picked: String?, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { option ->
            val isRight = picked != null && option == correct
            val isWrong = picked == option && option != correct
            val border = when {
                isRight -> LocalExtra.current.good
                isWrong -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Surface(
                onClick = { onPick(option) }, enabled = picked == null,
                shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (isRight || isWrong) 2.dp else 1.dp, border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(option, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = if (isRight) FontWeight.SemiBold else null)
                    if (isRight) Icon(Icons.Rounded.CheckCircle, "Bonne réponse", tint = LocalExtra.current.good)
                    if (isWrong) Icon(Icons.Rounded.Cancel, "Ta réponse, incorrecte", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Puce de choix, avec une sélection bien visible. */
@Composable
fun PickChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) = androidx.compose.material3.FilterChip(
    selected, onClick, label,
    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    ),
)

@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, content: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Surface(color = color, contentColor = content, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ScoreSummary(title: String, percent: Int, detail: String, onDone: () -> Unit, doneLabel: String = "Terminer") {
    Panel {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text("$percent %", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clearAndSetSemantics { contentDescription = "$percent pour cent" })
        Meter(percent)
        Muted(detail)
        BigButton(doneLabel, onClick = onDone)
    }
}

/** Renvoie une fonction qui exécute l'action après accord pour le micro. */
@Composable
fun rememberMicAction(onDenied: () -> Unit = {}): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val denied by rememberUpdatedState(onDenied)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val action = pending
        pending = null
        if (ok) action?.invoke() else denied()
    }
    return { action ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) action()
        else { pending = action; launcher.launch(Manifest.permission.RECORD_AUDIO) }
    }
}

const val MIC_DENIED = "Le micro est bloqué. Autorise-le dans Réglages du téléphone, Applications, My English Coach AI, Autorisations."

package com.myenglishcoach.ai.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.ai.ERROR_CATEGORIES
import com.myenglishcoach.ai.data.ActivityLog
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.data.CategoryCount
import com.myenglishcoach.ai.data.LearnerError
import com.myenglishcoach.ai.data.Settings
import com.myenglishcoach.ai.domain.PROGRAMME_DAYS
import com.myenglishcoach.ai.domain.Progress
import com.myenglishcoach.ai.domain.ProgressSummary
import com.myenglishcoach.ai.domain.SkillScore
import com.myenglishcoach.ai.domain.Srs
import com.myenglishcoach.ai.domain.WeekPoint
import com.myenglishcoach.ai.domain.routine
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.ListRow
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.Meter
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.Screen
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.Tag
import com.myenglishcoach.ai.ui.activityRoute
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.theme.LocalExtra
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardState(
    val settings: Settings,
    val summary: ProgressSummary,
    val activities: List<ActivityLog>,
    val wordsSeen: Int,
    val wordsLearned: Int,
    val due: Int,
    val errorCounts: List<CategoryCount>,
    val recentErrors: List<LearnerError>,
)

class DashboardViewModel(app: AppContainer) : ViewModel() {
    private val dao = app.learning.dao
    private val errors = combine(dao.errorCounts(), dao.recentErrors(5)) { a, b -> a to b }
    private val practice = combine(dao.activities(), dao.phoneticAttempts(), dao.conversations(), ::Triple)

    val state = combine(app.settings.flow, practice, dao.cards(), errors) { settings, (activities, phonetics, conversations), cards, (counts, recent) ->
        val today = app.learning.todayDate()
        DashboardState(
            settings,
            Progress.summarize(activities, phonetics, conversations.count { it.seconds > 0 }, settings.startDay, settings.minutesPerDay, today),
            activities, cards.size, cards.count(Srs::isLearned), cards.count { it.dueDay <= today.toEpochDay() }, counts, recent,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

fun ActivityType.label() = when (this) {
    ActivityType.VOCAB -> "Vocabulaire"
    ActivityType.GRAMMAR -> "Grammaire"
    ActivityType.SPEAKING -> "Conversation orale"
    ActivityType.LISTENING -> "Compréhension orale"
    ActivityType.WRITING -> "Écriture"
    ActivityType.REVIEW -> "Révision"
    ActivityType.PHONETICS -> "Phonétique"
    ActivityType.EVALUATION -> "Évaluation"
    ActivityType.PLACEMENT -> "Test de niveau"
}

fun ActivityType.icon() = when (this) {
    ActivityType.VOCAB -> Icons.Rounded.Translate
    ActivityType.GRAMMAR -> Icons.AutoMirrored.Rounded.MenuBook
    ActivityType.SPEAKING, ActivityType.PHONETICS -> Icons.Rounded.Mic
    ActivityType.LISTENING -> Icons.Rounded.Headphones
    ActivityType.WRITING -> Icons.Rounded.Edit
    ActivityType.REVIEW -> Icons.Rounded.Replay
    ActivityType.EVALUATION, ActivityType.PLACEMENT -> Icons.Rounded.Quiz
}

@Composable
fun HomeScreen(go: (String) -> Unit) {
    val vm = coachViewModel { DashboardViewModel(it) }
    val app = LocalContainer.current
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val day = s.summary.currentDay
    val plan = app.content.day(day)
    ScrollScreen(
        if (s.settings.name.isBlank()) "Bonjour" else "Bonjour ${s.settings.name}",
        actions = { IconButton({ go("settings") }) { Icon(Icons.Rounded.Settings, "Paramètres") } },
    ) {
        Panel(color = MaterialTheme.colorScheme.primary) {
            val on = MaterialTheme.colorScheme.onPrimary
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Jour $day", style = MaterialTheme.typography.displaySmall, color = on)
                Text(" sur $PROGRAMME_DAYS", Modifier.padding(bottom = 6.dp), color = on.copy(alpha = .8f))
            }
            Text(plan.title, style = MaterialTheme.typography.titleLarge, color = on)
            Text(plan.objective, color = on.copy(alpha = .9f))
            Meter(s.summary.percent, track = on.copy(alpha = .25f), bar = on)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${s.summary.percent} % du parcours", style = MaterialTheme.typography.labelLarge, color = on)
                if (s.summary.streak > 0) Text("${s.summary.streak} jour${if (s.summary.streak > 1) "s" else ""} d'affilée", style = MaterialTheme.typography.labelLarge, color = on)
            }
        }
        if (!app.aiReady()) {
            Notice("Il reste une étape pour parler avec le professeur : ajouter ta clé IA. Les leçons, elles, fonctionnent déjà.", action = "Configurer le professeur") { go("settings") }
        }
        BigButton("Parler avec mon professeur", icon = Icons.Rounded.Mic) { go("call?scenario=day&day=$day") }
        SectionTitle("Ta journée")
        DayBlocks(day, s, plan.grammarId, go)
        if (s.summary.completedDays.size == PROGRAMME_DAYS) Notice("Tu as terminé les 90 jours. Repasse le test de niveau pour mesurer tes progrès.", action = "Repasser le test") { go("placement") }
        else if (day % 30 == 1 && day > s.settings.startDay) Notice("Nouvelle phase : repasse le test de niveau pour mesurer tes progrès.", action = "Repasser le test") { go("placement") }
    }
}

@Composable
private fun DayBlocks(day: Int, s: DashboardState, grammarId: Int, go: (String) -> Unit) {
    val done = Progress.doneTypes(day, s.activities)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        routine(day, s.settings.minutesPerDay).forEach { block ->
            val extra = if (block.type == ActivityType.REVIEW && s.due > 0) ", ${s.due} mot${if (s.due > 1) "s" else ""} à revoir" else ""
            ListRow(block.type.label(), "${block.minutes} min$extra", block.type.icon(), trailing = { DoneMark(block.type in done) }) {
                go(activityRoute(block.type, day, grammarId))
            }
        }
        ListRow("Petite évaluation", "7 questions sur la journée", Icons.Rounded.Flag, trailing = { DoneMark(ActivityType.EVALUATION in done) }) { go("dayeval/$day") }
    }
}

@Composable
private fun DoneMark(done: Boolean) {
    if (done) Icon(Icons.Rounded.CheckCircle, "Terminé", tint = LocalExtra.current.good)
}

@Composable
fun DayScreen(day: Int, back: () -> Unit, go: (String) -> Unit) {
    val vm = coachViewModel { DashboardViewModel(it) }
    val app = LocalContainer.current
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val plan = app.content.day(day)
    ScrollScreen("Jour $day", back) {
        Text(plan.title, style = MaterialTheme.typography.headlineMedium)
        Panel {
            SectionTitle("Objectif")
            Text(plan.objective)
            SectionTitle("Leçon")
            Text(app.content.grammarLesson(plan.grammarId).title)
            SectionTitle("À l'oral")
            Text(plan.speaking)
            SectionTitle("À l'écrit")
            Text(plan.writing)
        }
        SectionTitle("Activités")
        DayBlocks(day, s, plan.grammarId, go)
    }
}

private val phases = listOf(
    Triple(1..30, "Fondations", "Te présenter, parler de ta journée, poser des questions simples."),
    Triple(31..60, "Fluidité", "Tenir une conversation plus naturelle et suivre des échanges intermédiaires."),
    Triple(61..90, "Anglais professionnel", "Communiquer avec assurance au travail et dans la vie quotidienne."),
)

@Composable
fun PathScreen(go: (String) -> Unit) {
    val vm = coachViewModel { DashboardViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    Screen("Parcours des 90 jours") { padding ->
        LazyVerticalGrid(
            GridCells.Adaptive(54.dp),
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            phases.forEachIndexed { i, (range, title, goal) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = if (i == 0) 0.dp else 18.dp, bottom = 4.dp)) {
                        Text("$title, jours ${range.first} à ${range.last}", style = MaterialTheme.typography.headlineSmall)
                        Muted(goal)
                    }
                }
                items(range.toList()) { day -> DayCell(day, day in s.summary.completedDays, day == s.summary.currentDay) { go("day/$day") } }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Muted("Tous les jours sont accessibles : tu peux avancer ou revenir en arrière.", Modifier.padding(vertical = 16.dp)) }
        }
    }
}

@Composable
private fun DayCell(day: Int, done: Boolean, current: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg = when { current -> scheme.primary; done -> scheme.primaryContainer; else -> scheme.surface }
    val fg = when { current -> scheme.onPrimary; done -> scheme.onPrimaryContainer; else -> scheme.onSurface }
    Box(
        Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.medium).background(bg).clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Jour $day" + (if (done) ", terminé" else "") + (if (current) ", en cours" else "") },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$day", color = fg, style = MaterialTheme.typography.titleMedium)
            if (done) Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = fg)
        }
    }
}

@Composable
fun StatsScreen(go: (String) -> Unit) {
    val vm = coachViewModel { DashboardViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val p = s.summary
    ScrollScreen("Ton bilan") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${p.percent} %", "du parcours", Modifier.weight(1f))
            StatTile(duration(p.totalMinutes), "d'apprentissage", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${p.sessions}", "sessions", Modifier.weight(1f))
            StatTile("${p.conversations}", "conversations", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${s.wordsSeen}", "mots étudiés", Modifier.weight(1f))
            StatTile("${s.wordsLearned}", "mots acquis", Modifier.weight(1f))
        }
        Panel {
            Text("Minutes par semaine", style = MaterialTheme.typography.titleMedium)
            WeekChart(p.weeks)
        }
        Panel {
            Text("Cette semaine", style = MaterialTheme.typography.titleMedium)
            if (p.thisWeekByType.isEmpty()) Muted("Aucune activité pour l'instant. Une conversation de dix minutes suffit pour lancer la semaine.")
            else {
                Text("${duration(p.thisWeekMinutes)} d'apprentissage.")
                p.thisWeekByType.entries.sortedByDescending { it.value }.forEach { (type, n) -> Muted("${type.label()} : $n") }
            }
        }
        Panel {
            Text("Progression par compétence", style = MaterialTheme.typography.titleMedium)
            Muted("Moyenne de tes 5 derniers résultats, et écart avec les 5 précédents.")
            Progress.SCORED.forEach { type -> SkillRow(if (type == ActivityType.SPEAKING) "Expression orale (phrases sans erreur)" else type.label(), p.skills.getValue(type)) }
            SkillRow("Phonétique, mesurée", SkillScore(p.measuredPhonetics, null))
            SkillRow("Phonétique, estimation", SkillScore(p.estimatedPhonetics, null))
            Muted("La mesure vient du moteur phonétique. L'estimation indique seulement si ton téléphone te comprend.")
        }
        Panel {
            Text("Erreurs fréquentes", style = MaterialTheme.typography.titleMedium)
            if (s.errorCounts.isEmpty()) Muted("Elles apparaîtront après tes premières conversations et tes premiers textes.")
            else {
                val max = s.errorCounts.maxOf { it.count }
                s.errorCounts.take(5).forEach { e ->
                    Row { Text(ERROR_CATEGORIES[e.category] ?: "Autre", Modifier.weight(1f)); Text("${e.count}") }
                    Meter(e.count * 100 / max)
                }
                SectionTitle("Dernières corrections")
                s.recentErrors.forEach { e ->
                    Muted(e.wrong)
                    Text(e.right)
                }
            }
        }
        val tests = s.activities.filter { it.type == ActivityType.PLACEMENT }
        if (tests.isNotEmpty()) Panel {
            Text("Tests de niveau", style = MaterialTheme.typography.titleMedium)
            Text(tests.takeLast(4).joinToString("  →  ") { it.detail })
        }
        ListRow("Évaluations", "Tests de la semaine et test de niveau", Icons.Rounded.Quiz) { go("evaluations") }
        ListRow("Historique des conversations", "Relire, réécouter, reprendre", Icons.Rounded.Replay) { go("history") }
    }
}

private fun duration(minutes: Int) = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)}"

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) = Panel(modifier) {
    Text(value, style = MaterialTheme.typography.headlineMedium)
    Muted(label)
}

@Composable
private fun SkillRow(label: String, score: SkillScore) {
    val recent = score.recent
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (recent != null && score.previous != null) {
                val d = recent - score.previous
                Tag(if (d > 0) "+$d" else "$d")
            }
            Text(if (recent == null) "à venir" else "$recent %", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
        Meter(recent ?: 0)
    }
}

/** Une seule série : pas de légende, la valeur est écrite au-dessus de chaque barre. */
@Composable
private fun WeekChart(weeks: List<WeekPoint>) {
    val bar = LocalExtra.current.bar
    val axis = MaterialTheme.colorScheme.outlineVariant
    val max = weeks.maxOf { it.minutes }.coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = weeks.joinToString { "Semaine du ${it.label} : ${it.minutes} minutes" }
        },
    ) {
        weeks.forEach { w ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (w.minutes > 0) "${w.minutes}" else "", style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                    val h = size.height * w.minutes / max
                    val width = 24.dp.toPx().coerceAtMost(size.width * .6f)
                    val r = 4.dp.toPx()
                    if (h > 0) {
                        val x = (size.width - width) / 2
                        drawRoundRect(bar, Offset(x, size.height - h), Size(width, h), CornerRadius(r))
                        if (h > r) drawRect(bar, Offset(x, size.height - r), Size(width, r))
                    }
                    drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                }
                Text(w.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

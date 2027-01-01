package com.myenglishcoach.ai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.ui.screens.AccentsScreen
import com.myenglishcoach.ai.ui.screens.ConversationScreen
import com.myenglishcoach.ai.ui.screens.DayEvaluationScreen
import com.myenglishcoach.ai.ui.screens.DayScreen
import com.myenglishcoach.ai.ui.screens.EvaluationsScreen
import com.myenglishcoach.ai.ui.screens.GrammarLessonScreen
import com.myenglishcoach.ai.ui.screens.GrammarListScreen
import com.myenglishcoach.ai.ui.screens.HistoryDetailScreen
import com.myenglishcoach.ai.ui.screens.HistoryScreen
import com.myenglishcoach.ai.ui.screens.HomeScreen
import com.myenglishcoach.ai.ui.screens.ListeningListScreen
import com.myenglishcoach.ai.ui.screens.ListeningScreen
import com.myenglishcoach.ai.ui.screens.PathScreen
import com.myenglishcoach.ai.ui.screens.PhoneticsScreen
import com.myenglishcoach.ai.ui.screens.PlacementScreen
import com.myenglishcoach.ai.ui.screens.PracticeScreen
import com.myenglishcoach.ai.ui.screens.ReviewScreen
import com.myenglishcoach.ai.ui.screens.SettingsScreen
import com.myenglishcoach.ai.ui.screens.ShadowingScreen
import com.myenglishcoach.ai.ui.screens.SoundScreen
import com.myenglishcoach.ai.ui.screens.StatsScreen
import com.myenglishcoach.ai.ui.screens.TalkScreen
import com.myenglishcoach.ai.ui.screens.VocabListScreen
import com.myenglishcoach.ai.ui.screens.VocabScreen
import com.myenglishcoach.ai.ui.screens.WeekEvaluationScreen
import com.myenglishcoach.ai.ui.screens.WelcomeScreen
import com.myenglishcoach.ai.ui.screens.WritingScreen
import com.myenglishcoach.ai.ui.theme.CoachTheme

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Accueil", Icons.Rounded.Home),
    Tab("path", "Parcours", Icons.Rounded.Route),
    Tab("talk", "Parler", Icons.Rounded.Mic),
    Tab("practice", "Pratiquer", Icons.Rounded.FitnessCenter),
    Tab("stats", "Bilan", Icons.Rounded.BarChart),
)

/** Écran correspondant à une activité du jour. */
fun activityRoute(type: ActivityType, day: Int, grammarId: Int): String = when (type) {
    ActivityType.VOCAB -> "vocab/$day"
    ActivityType.GRAMMAR -> "grammar/$grammarId/$day"
    ActivityType.SPEAKING -> "call?scenario=day&day=$day"
    ActivityType.LISTENING -> "listening/$day"
    ActivityType.WRITING -> "writing/$day"
    ActivityType.REVIEW -> "review/$day"
    else -> "dayeval/$day"
}

@Composable
fun AppRoot(container: AppContainer, startRoute: String? = null) {
    CompositionLocalProvider(LocalContainer provides container) {
        CoachTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                val nav = rememberNavController()
                val start = startRoute ?: if (container.settings.current.onboarded) "home" else "welcome"
                Column {
                    val entry by nav.currentBackStackEntryAsState()
                    val route = entry?.destination?.route
                    val showTabs = tabs.any { it.route == route }
                    Box(Modifier.weight(1f).then(if (showTabs) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
                        Routes(nav, start)
                    }
                    if (showTabs) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = route == tab.route,
                                onClick = {
                                    nav.navigate(tab.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, null) },
                                label = { Text(tab.label, maxLines = 1) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Routes(nav: NavHostController, start: String) {
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val int = { name: String -> navArgument(name) { type = NavType.IntType } }
    NavHost(nav, startDestination = start) {
        composable("welcome") {
            WelcomeScreen(onDone = { test -> nav.navigate(if (test) "placement?first=true" else "home") { popUpTo(0) } })
        }
        composable("placement?first={first}", listOf(navArgument("first") { type = NavType.BoolType; defaultValue = false })) {
            val first = it.arguments!!.getBoolean("first")
            PlacementScreen(first, onExit = { if (first) nav.navigate("home") { popUpTo(0) } else back() })
        }
        composable("home") { HomeScreen(go) }
        composable("path") { PathScreen(go) }
        composable("talk") { TalkScreen(go) }
        composable("practice") { PracticeScreen(go) }
        composable("stats") { StatsScreen(go) }
        composable("day/{day}", listOf(int("day"))) { DayScreen(it.arguments!!.getInt("day"), back, go) }
        composable(
            "call?scenario={scenario}&day={day}&resume={resume}",
            listOf(
                navArgument("scenario") { defaultValue = "free" },
                navArgument("day") { type = NavType.IntType; defaultValue = 0 },
                navArgument("resume") { type = NavType.LongType; defaultValue = 0L },
            ),
        ) {
            val a = it.arguments!!
            ConversationScreen(a.getString("scenario")!!, a.getInt("day"), a.getLong("resume"), back, go)
        }
        composable("grammar") { GrammarListScreen(back, go) }
        composable("grammar/{id}/{day}", listOf(int("id"), int("day"))) {
            GrammarLessonScreen(it.arguments!!.getInt("id"), it.arguments!!.getInt("day"), back)
        }
        composable("vocab") { VocabListScreen(back, go) }
        composable("vocab/{day}", listOf(int("day"))) { VocabScreen(it.arguments!!.getInt("day"), back) }
        composable("review/{day}", listOf(int("day"))) { ReviewScreen(it.arguments!!.getInt("day"), back) }
        composable("listening") { ListeningListScreen(back, go) }
        composable("listening/{day}", listOf(int("day"))) { ListeningScreen(it.arguments!!.getInt("day"), back) }
        composable("writing/{day}", listOf(int("day"))) { WritingScreen(it.arguments!!.getInt("day"), back, go) }
        composable("phonetics") { PhoneticsScreen(back, go) }
        composable("sound/{id}") { SoundScreen(it.arguments!!.getString("id")!!, back, go) }
        composable("accents") { AccentsScreen(back) }
        composable("shadowing") { ShadowingScreen(back, go) }
        composable("history") { HistoryScreen(back, go) }
        composable("history/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            HistoryDetailScreen(it.arguments!!.getLong("id"), back, go)
        }
        composable("evaluations") { EvaluationsScreen(back, go) }
        composable("weekeval/{week}", listOf(int("week"))) { WeekEvaluationScreen(it.arguments!!.getInt("week"), back) }
        composable("dayeval/{day}", listOf(int("day"))) { DayEvaluationScreen(it.arguments!!.getInt("day"), back) }
        composable("settings") { SettingsScreen(back) }
    }
}

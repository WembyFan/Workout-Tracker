package com.trainlog.app.ui


import androidx.activity.compose.BackHandler

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trainlog.app.data.Store

object Palette {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF4CBB17)
    val DoneRow = Color(0xFF1B3A0C)
    val Card = Color(0xFF1C1C1E)
    val Raised = Color(0xFF2C2C2E)
    val Border = Color(0xFF3A3A3C)
    val Grey = Color(0xFF8E8E93)
}

private val TrainLogColors = darkColorScheme(
    primary = Palette.Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B3A6E),
    onPrimaryContainer = Color.White,
    secondary = Palette.Blue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF1F3A5F),
    onSecondaryContainer = Color.White,
    tertiary = Palette.Blue,
    tertiaryContainer = Color(0xFF0B3A6E),
    onTertiaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Palette.Raised,
    onSurfaceVariant = Palette.Grey,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111113),
    surfaceContainer = Color(0xFF141416),
    surfaceContainerHigh = Palette.Card,
    surfaceContainerHighest = Palette.Card,
    surfaceBright = Palette.Raised,
    outline = Palette.Border,
    outlineVariant = Palette.Raised,
    error = Color(0xFFFF453A),
)

/** Always dark: black background, white text, blue for selected items and buttons. */
@Composable
fun TrainLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TrainLogColors, content = content)
}

sealed interface Route {
    data object Workout : Route
    data class Template(val id: Long?) : Route
    data class Session(val id: Long) : Route
    data class Exercise(val name: String) : Route
}

class Nav(val push: (Route) -> Unit, val pop: () -> Unit)

enum class Tab(val label: String, val emoji: String) {
    HOME("Calendar", "📅"),
    GYM("Gym", "🏋️"),
    FIELD("Cardio/Rugby", "🏉"),
    PROGRESS("Progress", "📈"),
    BODY("Body", "⚖️"),
}

@Composable
fun App() {
    val data by Store.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // Swipe left/right between the bottom tabs.
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tab.ordinal) { Tab.entries.size }
    LaunchedEffect(tab) { if (pager.currentPage != tab.ordinal) pager.animateScrollToPage(tab.ordinal) }
    LaunchedEffect(pager.settledPage) { tab = Tab.entries[pager.settledPage] }
    val stack = remember { mutableStateListOf<Route>() }
    val nav = remember {
        Nav(
            push = { stack.add(it) },
            pop = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
        )
    }
    BackHandler(enabled = stack.isNotEmpty()) { nav.pop() }

    // Requests from outside the app (the home-screen widget).
    val launch = LaunchRequest.pending
    LaunchedEffect(launch) {
        when (launch) {
            LaunchRequest.OPEN_WORKOUT -> { stack.clear(); stack.add(Route.Workout) }
            LaunchRequest.OPEN_GYM -> { stack.clear(); tab = Tab.GYM }
            else -> {}
        }
        LaunchRequest.pending = null
    }

    val route = stack.lastOrNull()

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = {
            Column {
                RestTimerBar(if (route != null) Modifier.navigationBarsPadding() else Modifier)
                if (route == null) {
                    NavigationBar {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = pager.currentPage == t.ordinal,
                                onClick = { tab = t },
                                icon = { Text(t.emoji, fontSize = 20.sp) },
                                label = { Text(t.label, maxLines = 1, softWrap = false, fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            when (route) {
                null -> androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    when (Tab.entries[page]) {
                        Tab.HOME -> HomeScreen(data, nav)
                        Tab.GYM -> GymScreen(data, nav)
                        Tab.FIELD -> FieldScreen(data)
                        Tab.PROGRESS -> ProgressScreen(data)
                        Tab.BODY -> BodyScreen(data)
                    }
                }
                Route.Workout -> WorkoutScreen(data, nav)
                is Route.Template -> TemplateEditor(data, route.id, nav)
                is Route.Session -> SessionScreen(data, route.id, nav)
                is Route.Exercise -> ExerciseScreen(data, route.name, nav)
            }
        }
    }
    PrBannerHost(Modifier.align(androidx.compose.ui.Alignment.TopCenter).statusBarsPadding())
    }
    FinishSummary.current?.let { s -> SummaryDialog(s) { FinishSummary.current = null } }
}

/** Set by MainActivity when opened from the widget; App acts on it once. */
object LaunchRequest {
    const val OPEN_WORKOUT = "workout"
    const val OPEN_GYM = "gym"
    var pending by mutableStateOf<String?>(null)
}

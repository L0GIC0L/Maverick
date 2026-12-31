package com.l0gic0l.maverick.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.key
import com.l0gic0l.maverick.ui.adaptive.splitAt
import com.l0gic0l.maverick.ui.adaptive.currentFold
import com.l0gic0l.maverick.ui.settings.SETTINGS_FIRST
import com.l0gic0l.maverick.ui.settings.SettingsPageScreen
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.maverick.data.*
import com.l0gic0l.maverick.ui.AppModel
import com.l0gic0l.maverick.ui.adaptive.*
import com.l0gic0l.maverick.ui.components.*
import com.l0gic0l.maverick.ui.expressive.*
import com.l0gic0l.maverick.ui.motion.*
import com.l0gic0l.maverick.ui.theme.*
import androidx.compose.foundation.layout.Arrangement

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.NavigationEvent
import com.l0gic0l.maverick.ui.effects.PageBackdrop
import com.l0gic0l.maverick.ui.settings.SettingsScreen
import com.l0gic0l.maverick.film.*
import com.l0gic0l.maverick.ui.films.*
import com.l0gic0l.maverick.ui.gimbal.GimbalScreen
import com.l0gic0l.maverick.ui.shoot.ShootScreen
import androidx.compose.material.icons.outlined.ControlCamera

internal enum class Tab(val label: String, val icon: ImageVector, val chosen: ImageVector, val route: String) {
    FILMS("Films", Icons.Outlined.Movie, Icons.Rounded.Movie, "films"),
    GIMBAL("Gimbal", Icons.Outlined.ControlCamera, Icons.Rounded.ControlCamera, "gimbal"),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Rounded.Settings, "settings"),
}

/** The whole app. */
@Composable
fun Shell(model: AppModel, fold: Fold = rememberFold()) {
    val prefs by model.prefs.collectAsStateWithLifecycle()
    SideEffect { AnimationSpeed.user = prefs.motionSpeed.factor }
    MaverickTheme(prefs) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalFold provides fold, LocalRoom provides roomFor(maxWidth, maxHeight, fold)) { Frame(model, prefs) }
        }
    }
}

@Composable
private fun Frame(model: AppModel, prefs: UiPrefs) {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    var tab by rememberSaveable { mutableStateOf(Tab.FILMS) }
    Tab.entries.firstOrNull { it.route == route }?.let { if (it != tab) SideEffect { tab = it } }
    val messages = remember { SnackbarHostState() }
    val motion = rememberScreenMotion(prefs.transition)
    // The page of Settings that is open.
    var setting by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { model.told.collect { messages.showSnackbar(it) } }
    Bars()

    val room = LocalRoom.current
    // The camera has the screen for itself.
    val filming = route?.startsWith("shoot") == true
    val wide = room == Room.RAIL || room == Room.PAIR || room == Room.BOOK
    val pair = room == Room.PAIR || room == Room.BOOK
    fun go(t: Tab) { if (t == Tab.SETTINGS && t == tab) setting = null; nav.toTab(t.route, t == tab) }
    // Behind the page that changes a preset is always the preset itself.
    fun edit(p: Preset) { nav.navigate("preset/${p.id}") { popUpTo("films") }; nav.navigate("edit/${p.id}") { launchSingleTop = true } }
    val drift by animateFloatAsState(if ((route ?: "films") == "films") 1f else 0f, tween(220), label = "backdrop")
    Box(Modifier.fillMaxSize()) {
        if (drift > 0) PageBackdrop(prefs.backdrop, Modifier.fillMaxSize().graphicsLayer { alpha = drift })
        Row(Modifier.fillMaxSize()) {
            if (wide && !filming) NavigationRail(containerColor = Color.Transparent) {
                Spacer(Modifier.weight(1f))
                for (t in Tab.entries) NavigationRailItem(t == tab, { go(t) }, { TabIcon(t, t == tab) }, label = { Text(t.label) })
                Spacer(Modifier.weight(1f))
            }
            Column(Modifier.weight(1f).then(if (wide && !filming) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier)) {
                Box(Modifier.weight(1f).notesTouch(motion).then(if (wide || filming) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))) {
                    CompositionLocalProvider(LocalReachesBottom provides (wide || filming)) {
                        Pages(nav, "films", motion, { 1 - drift }) { gesture ->
                            screen("films", gesture, motion) { FilmsScreen(model, { go(Tab.GIMBAL) }, { nav.navigate("preset/${it.id}") { launchSingleTop = true } }, ::edit) { nav.navigate("film/${it.id}") { launchSingleTop = true } } }
                            screen("gimbal", gesture, motion) { GimbalScreen(model) }
                            screen("settings", gesture, motion) {
                                // Beside the list there is always a page.
                                val page = setting ?: if (pair) SETTINGS_FIRST else null
                                BackHandler(setting != null) { setting = null }
                                ListAndPage(page, pair, { SettingsScreen(model, page.takeIf { pair }, setting == null || pair) { setting = it } }) { id -> SettingsPageScreen(model, id, if (pair) null else ({ setting = null })) }
                            }
                            screen("preset/{id}", gesture, motion) { e -> PresetScreen(model, e.arguments?.getString("id").orEmpty(), { if (e.resumed) nav.popBackStack() }, ::edit) { film -> nav.navigate("film/${film.id}") { popUpTo("films") } } }
                            screen("edit/{id}", gesture, motion) { e -> EditScreen(model, e.arguments?.getString("id").orEmpty()) { if (e.resumed) nav.popBackStack() } }
                            screen("film/{id}", gesture, motion) { e -> FilmScreen(model, e.arguments?.getString("id").orEmpty(), { if (e.resumed) nav.popBackStack() }) { film, i -> nav.navigate("shoot/${film.id}/$i") { launchSingleTop = true } } }
                            screen("shoot/{id}/{shot}", gesture, motion) { e -> ShootScreen(model, e.arguments?.getString("id").orEmpty(), e.arguments?.getString("shot")?.toIntOrNull() ?: 0) { if (e.resumed) nav.popBackStack() } }
                        }
                    }
                }
                if (!wide && !filming && !keyboardUp) ShortNavigationBar(containerColor = ShortNavigationBarDefaults.containerColor.let { it.copy(alpha = it.alpha * (1 - drift)) }) { for (t in Tab.entries) ShortNavigationBarItem(t == tab, { go(t) }, { TabIcon(t, t == tab) }, { Text(t.label) }) }
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = if (!wide) 72.dp else 0.dp))
    }
}

private val NavBackStackEntry.resumed get() = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

/** Opens a tab as it was left, or, touched [again], at its first page. */
private fun NavController.toTab(route: String, again: Boolean) {
    if (again && popBackStack(route, false)) return
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** An icon that does a small hop or turn when it is chosen. */
@Composable
private fun TabIcon(tab: Tab, chosen: Boolean) {
    val at by animateFloatAsState(if (chosen) 1f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "tab")
    Icon(if (chosen) tab.chosen else tab.icon, null, Modifier.graphicsLayer {
        when (tab) {
            Tab.FILMS -> translationY = -8.dp.toPx() * at * (1 - at) * 4
            Tab.GIMBAL -> rotationZ = 180 * at
            Tab.SETTINGS -> rotationZ = 90 * at
        }
    })
}

/*
 * The back gesture scrubs these with the finger, like Android's Settings: the shrink shows from the start of the drag,
 * the slide and the fade come once the finger lets go.
 */
private const val GESTURE = 400
private val gestureExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { edge ->
    val side = if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1
    scaleOut(tween(GESTURE, easing = LinearOutSlowInEasing), targetScale = 0.9f, transformOrigin = TransformOrigin.Center) +
        slideOutHorizontally(tween(GESTURE, easing = EaseInCubic)) { side * it / 3 } +
        fadeOut(keyframes { durationMillis = GESTURE; 1f at GESTURE / 2 using LinearEasing })
}
private val gestureEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { fadeIn(tween(GESTURE, easing = LinearEasing), initialAlpha = 0.5f) }

private val TABS = Tab.entries.map { it.route }
/** From one tab to another is no way deeper into the app, so the new one only fades in, a little smaller at first. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() = initialState.destination.route in TABS && targetState.destination.route in TABS

@Composable
private fun Pages(nav: NavHostController, start: String, motion: ScreenMotion, ground: () -> Float, build: NavGraphBuilder.(BackGestureState) -> Unit) {
    val gesture = rememberBackGesture()
    val come = fadeIn(tween(220, 60)) + scaleIn(tween(280, 60, LinearOutSlowInEasing), 0.96f)
    val go = fadeOut(tween(90))
    NavHost(
        nav, start,
        // A solid background so screens never show through each other mid-transition, but for the page with a backdrop.
        MaterialTheme.colorScheme.background.let { c -> Modifier.fillMaxSize().drawBehind { drawRect(c, alpha = ground()) } },
        enterTransition = { if (betweenTabs()) come else motion.enter(targetState.id) },
        exitTransition = { if (betweenTabs()) go else motion.exit(targetState.id) },
        popEnterTransition = { if (betweenTabs()) come else motion.popEnter(initialState.id) },
        popExitTransition = { if (betweenTabs()) go else motion.popExit(initialState.id) },
        predictivePopEnterTransition = gestureEnter,
        predictivePopExitTransition = { edge -> motion.gestureStarted(); gestureExit(edge) },
    ) { build(gesture) }
}

private fun NavGraphBuilder.screen(route: String, gesture: BackGestureState, motion: ScreenMotion, content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit) {
    composable(route) { entry ->
        val settled = transition.currentState == transition.targetState
        Box(Modifier.fillMaxSize().roundedWhileMoving(this, motion, entry.id).predictiveBack(this, gesture)) {
            CompositionLocalProvider(LocalScreenSettled provides settled) { content(entry) }
        }
    }
}

/** A list, and [beside] it the page that was opened from it, on either side of a fold. Where there is no room for both, the page lies on top. */
@Composable
private fun ListAndPage(beside: String?, pair: Boolean, list: @Composable () -> Unit, page: @Composable (String) -> Unit) {
    var origin by remember { mutableStateOf<Offset?>(null) }
    val settled = LocalScreenSettled.current
    val hinge = currentFold().hinge
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { if (settled) origin = it.positionInWindow() }) {
        val (from, to) = splitAt(hinge, origin, true, constraints.maxWidth)
        val density = LocalDensity.current
        // The list stays the same one, so that it keeps its place when a page opens and closes.
        Box(if (beside != null && pair) Modifier.fillMaxHeight().width(with(density) { from.toDp() }) else Modifier.fillMaxSize()) { list() }
        if (beside != null) Box((if (pair) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(with(density) { (constraints.maxWidth - to).toDp() }) else Modifier.fillMaxSize()).background(MaterialTheme.colorScheme.background)) { key(beside) { page(beside) } }
    }
}

/** The icons in the bars of the phone suit the theme of the app, not that of the phone. */
@Composable
private fun Bars() {
    val view = LocalView.current
    val dark = LocalDark.current
    val activity = LocalActivity.current
    LaunchedEffect(activity, dark) {
        val window = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
}

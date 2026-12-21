package io.github.leonardroepcke.fallow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.ui.kit.BottomBar
import io.github.leonardroepcke.fallow.ui.kit.FallowTheme
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.NavItem
import io.github.leonardroepcke.fallow.ui.kit.ToastHost
import io.github.leonardroepcke.fallow.ui.kit.Toaster
import io.github.leonardroepcke.fallow.ui.kit.palette
import io.github.leonardroepcke.fallow.ui.screens.AppDetailScreen
import io.github.leonardroepcke.fallow.ui.screens.BedtimeScreen
import io.github.leonardroepcke.fallow.ui.screens.FocusScreen
import io.github.leonardroepcke.fallow.ui.screens.GroupEditorScreen
import io.github.leonardroepcke.fallow.ui.screens.OnboardingScreen
import io.github.leonardroepcke.fallow.ui.screens.PermissionsScreen
import io.github.leonardroepcke.fallow.ui.screens.ProfileEditorScreen
import io.github.leonardroepcke.fallow.ui.screens.ReportScreen
import io.github.leonardroepcke.fallow.ui.screens.RuleEditorScreen
import io.github.leonardroepcke.fallow.ui.screens.RulesScreen
import io.github.leonardroepcke.fallow.ui.screens.SettingsScreen
import io.github.leonardroepcke.fallow.ui.screens.StatsScreen
import io.github.leonardroepcke.fallow.ui.screens.StrictModeScreen
import io.github.leonardroepcke.fallow.ui.screens.TodayScreen

private val tabs = listOf(
    Route.Today to NavItem("today", "Today", Glyph.TODAY),
    Route.Stats to NavItem("stats", "Stats", Glyph.CHART),
    Route.Rules to NavItem("rules", "Rules", Glyph.SHIELD),
    Route.Focus to NavItem("focus", "Focus", Glyph.TIMER),
    Route.Settings to NavItem("settings", "Settings", Glyph.SETTINGS),
)

private fun pushed(stack: List<Route>, route: Route): List<Route> =
    if (tabs.any { it.first == route }) listOf(Route.Today, route).distinct() else stack + route

private fun closedRoutes(before: List<Route>, after: List<Route>): List<Route> =
    before.filter { route -> route !in after && tabs.none { it.first == route } }

@Composable
fun FallowApp(hub: Hub, startRoute: Route = Route.Today) {
    val config by hub.config.collectAsStateWithLifecycle()
    val initial = if (config.preferences.onboardingDone) pushed(emptyList(), startRoute) else listOf(Route.Onboarding)
    var stack by rememberSaveable(startRoute, config.preferences.onboardingDone, stateSaver = routesSaver) {
        mutableStateOf(initial)
    }
    val saved = rememberSaveableStateHolder()
    val navigator = remember(startRoute, config.preferences.onboardingDone) {
        val show = { next: List<Route> ->
            closedRoutes(stack, next).forEach { saved.removeState(it.toString()) }
            stack = next
        }
        Navigator(open = { show(pushed(stack, it)) }, back = { if (stack.size > 1) show(stack.dropLast(1)) })
    }
    val toaster = remember { Toaster() }
    BackHandler(enabled = stack.size > 1) { navigator.back() }
    FallowTheme(config.preferences.appearance) {
        CompositionLocalProvider(
            LocalHub provides hub,
            LocalNavigator provides navigator,
            LocalToaster provides toaster,
        ) {
            Shell(stack.last(), navigator, toaster, saved)
        }
    }
}

@Composable
private fun Shell(route: Route, navigator: Navigator, toaster: Toaster, saved: SaveableStateHolder) {
    val tab = tabs.firstOrNull { it.first == route }
    Box(Modifier.fillMaxSize().background(palette.background)) {
        saved.SaveableStateProvider(route.toString()) { RouteContent(route) }
        if (tab != null) {
            BottomBar(
                items = tabs.map { it.second },
                selected = tab.second.key,
                onSelect = { key -> navigator.open(tabs.first { it.second.key == key }.first) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        ToastHost(toaster, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun RouteContent(route: Route) {
    when (route) {
        Route.Today -> TodayScreen()
        Route.Stats -> StatsScreen()
        Route.Rules -> RulesScreen()
        Route.Focus -> FocusScreen()
        Route.Settings -> SettingsScreen()
        is Route.AppDetail -> AppDetailScreen(route.packageName)
        is Route.RuleEditor -> RuleEditorScreen(route.ruleId, route.presetPackage, route.template)
        is Route.GroupEditor -> GroupEditorScreen(route.groupId)
        is Route.ProfileEditor -> ProfileEditorScreen(route.profileId)
        Route.Bedtime -> BedtimeScreen()
        Route.StrictMode -> StrictModeScreen()
        Route.Permissions -> PermissionsScreen()
        Route.Report -> ReportScreen()
        Route.Onboarding -> OnboardingScreen()
    }
}

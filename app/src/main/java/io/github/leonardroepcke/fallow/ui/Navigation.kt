package io.github.leonardroepcke.fallow.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.ui.kit.Toaster

sealed interface Route {
    data object Today : Route
    data object Stats : Route
    data object Rules : Route
    data object Focus : Route
    data object Settings : Route
    data class AppDetail(val packageName: String) : Route
    data class RuleEditor(val ruleId: String?, val presetPackage: String? = null) : Route
    data class GroupEditor(val groupId: String?) : Route
    data class ProfileEditor(val profileId: String?) : Route
    data object Bedtime : Route
    data object StrictMode : Route
    data object Permissions : Route
    data object Report : Route
    data object Onboarding : Route
}

class Navigator(val open: (Route) -> Unit, val back: () -> Unit)

val LocalHub = staticCompositionLocalOf<Hub> { error("Hub missing") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator missing") }
val LocalToaster = staticCompositionLocalOf<Toaster> { error("Toaster missing") }

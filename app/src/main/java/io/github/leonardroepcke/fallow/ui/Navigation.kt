package io.github.leonardroepcke.fallow.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.core.RuleTemplate
import io.github.leonardroepcke.fallow.ui.kit.Toaster
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route {
    @Serializable
    data object Today : Route

    @Serializable
    data object Stats : Route

    @Serializable
    data object Rules : Route

    @Serializable
    data object Focus : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data class AppDetail(val packageName: String) : Route

    @Serializable
    data class RuleEditor(
        val ruleId: String?,
        val presetPackage: String? = null,
        val template: RuleTemplate? = null,
    ) : Route

    @Serializable
    data class GroupEditor(val groupId: String?) : Route

    @Serializable
    data class ProfileEditor(val profileId: String?) : Route

    @Serializable
    data object Bedtime : Route

    @Serializable
    data object StrictMode : Route

    @Serializable
    data object Permissions : Route

    @Serializable
    data object Report : Route

    @Serializable
    data object Onboarding : Route
}

class Navigator(val open: (Route) -> Unit, val back: () -> Unit)

val LocalHub = staticCompositionLocalOf<Hub> { error("Hub missing") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator missing") }
val LocalToaster = staticCompositionLocalOf<Toaster> { error("Toaster missing") }

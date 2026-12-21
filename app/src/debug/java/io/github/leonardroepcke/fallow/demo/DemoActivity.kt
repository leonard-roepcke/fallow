package io.github.leonardroepcke.fallow.demo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.leonardroepcke.fallow.core.Appearance
import io.github.leonardroepcke.fallow.core.Bypass
import io.github.leonardroepcke.fallow.core.Cause
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.Preferences
import io.github.leonardroepcke.fallow.ui.FallowApp
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.FallowTheme
import io.github.leonardroepcke.fallow.ui.screens.BlockScreen

data class DemoRequest(val route: String, val isDark: Boolean, val state: DemoState)

fun demoRoute(name: String): Route {
    val argument = name.substringAfter(':', "").ifEmpty { null }
    return when (name.substringBefore(':')) {
        "stats" -> Route.Stats
        "rules" -> Route.Rules
        "focus" -> Route.Focus
        "settings" -> Route.Settings
        "app" -> Route.AppDetail(argument ?: "com.instagram.android")
        "rule" -> Route.RuleEditor(argument)
        "group" -> Route.GroupEditor(argument)
        "profile" -> Route.ProfileEditor(argument)
        "bedtime" -> Route.Bedtime
        "strict" -> Route.StrictMode
        "permissions" -> Route.Permissions
        "report" -> Route.Report
        "onboarding" -> Route.Onboarding
        else -> Route.Today
    }
}

private fun demoBlock(kind: String?): Decision.Block {
    val rule = demoConfig.rules.first()
    val bypass = when (kind) {
        "firm" -> Bypass.Challenge("I want to use this app and I know why", listOf(5, 10), 10)
        "strict" -> Bypass.None
        else -> Bypass.Wait(10, listOf(5, 15, 30))
    }
    return Decision.Block(
        cause = Cause.ByRule(rule),
        subject = "rule:${rule.id}",
        reason = "You used 1 h of 1 h today.",
        until = System.currentTimeMillis() + 4 * 3_600_000L,
        bypass = bypass,
        earnedMinutesUsable = 15,
    )
}

@Composable
private fun Demo(request: DemoRequest, onLeave: () -> Unit) {
    val appearance = if (request.isDark) Appearance.DARK else Appearance.LIGHT
    val onboarded = !request.route.startsWith("onboarding")
    val hub = remember { demoHub(request.state, Preferences(appearance, onboardingDone = onboarded)) }
    if (!request.route.startsWith("block")) {
        FallowApp(hub, demoRoute(request.route))
        return
    }
    FallowTheme(appearance) {
        CompositionLocalProvider(LocalHub provides hub) {
            BlockScreen(
                demoBlock(request.route.substringAfter(':', "soft")),
                "com.instagram.android",
                { _, _ -> onLeave() },
                onLeave,
            )
        }
    }
}

class DemoActivity : ComponentActivity() {
    private var request by mutableStateOf(DemoRequest("today", false, DemoState.NORMAL))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        request = requestOf(intent)
        setContent { key(request) { Demo(request, ::finish) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = requestOf(intent)
    }

    private fun requestOf(intent: Intent): DemoRequest {
        val state = DemoState.entries.firstOrNull { it.name.equals(intent.getStringExtra("state"), ignoreCase = true) }
        val isDark = intent.getBooleanExtra("dark", false) || intent.getStringExtra("dark") == "true"
        return DemoRequest(intent.getStringExtra("route") ?: "today", isDark, state ?: DemoState.NORMAL)
    }
}

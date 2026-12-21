package io.github.leonardroepcke.fallow

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.leonardroepcke.fallow.ui.FallowApp
import io.github.leonardroepcke.fallow.ui.Route

class MainActivity : ComponentActivity() {
    private var route by mutableStateOf<Route>(Route.Today)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        route = routeOf(intent)
        val hub = (application as FallowApplication).hub
        setContent { FallowApp(hub, route) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra(EXTRA_ROUTE)) route = routeOf(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as FallowApplication).hub.refresh()
    }

    private fun routeOf(intent: Intent): Route {
        val packageName = intent.getStringExtra(EXTRA_PACKAGE)
        return when (intent.getStringExtra(EXTRA_ROUTE)) {
            "stats" -> Route.Stats
            "rules" -> Route.Rules
            "focus" -> Route.Focus
            "report" -> Route.Report
            "permissions" -> Route.Permissions
            "bedtime" -> Route.Bedtime
            "app" -> packageName?.let(Route::AppDetail) ?: Route.Today
            else -> Route.Today
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val EXTRA_PACKAGE = "package"
    }
}

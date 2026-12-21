package io.github.leonardroepcke.fallow.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Base64
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.android.RealHub
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Session
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.decodeConfig
import io.github.leonardroepcke.fallow.core.encodeConfig
import io.github.leonardroepcke.fallow.core.encodeRuntime
import io.github.leonardroepcke.fallow.core.runCommand
import kotlinx.coroutines.launch

class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fallow = context.applicationContext as FallowApplication
        val pending = goAsync()
        fallow.scope.launch {
            pending.resultData = runCatching { answer(fallow.hub, intent) }.getOrElse { it.toString() }
            pending.finish()
        }
    }

    private suspend fun answer(hub: RealHub, intent: Intent): String =
        when (intent.action?.substringAfterLast('.')) {
            "CONFIG" -> setConfig(hub, intent)
            "FOCUS" -> hub.startFocus(profileOf(intent)).toString()
            "RUN" -> runCommand(hub, intent.getStringExtra("line").orEmpty()).joinToString("\n")
            "RESET" -> hub.replace(Session(Config(), RuntimeState())).let { "reset" }
            "STATE" -> stateOf(hub)
            else -> "unknown action"
        }

    private fun setConfig(hub: RealHub, intent: Intent): String {
        val encoded = intent.getStringExtra("base64")?.let { String(Base64.decode(it, Base64.DEFAULT)) }
        val config = (encoded ?: intent.getStringExtra("json"))?.let(::decodeConfig) ?: return "invalid config"
        hub.replace(Session(config, hub.runtime.value))
        return "applied"
    }

    private fun profileOf(intent: Intent) = FocusProfile(
        id = "debug",
        name = "Debug focus",
        focusMinutes = intent.getIntExtra("minutes", 1),
        breakMinutes = intent.getIntExtra("break", 1),
        rounds = intent.getIntExtra("rounds", 1),
        strictness = Strictness.valueOf(intent.getStringExtra("strictness") ?: Strictness.SOFT.name),
    )

    private fun stateOf(hub: RealHub): String = listOf(
        "config=${encodeConfig(hub.config.value)}",
        "runtime=${encodeRuntime(hub.runtime.value)}",
        "today=${hub.today.value}",
        "permissions=${hub.permissions.value}",
    ).joinToString("\n")
}

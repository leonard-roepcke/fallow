package io.github.leonardroepcke.fallow.android

import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.core.Cause
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.LocalToaster
import io.github.leonardroepcke.fallow.ui.Navigator
import io.github.leonardroepcke.fallow.ui.kit.FallowTheme
import io.github.leonardroepcke.fallow.ui.kit.ToastHost
import io.github.leonardroepcke.fallow.ui.kit.Toaster
import io.github.leonardroepcke.fallow.ui.kit.palette
import io.github.leonardroepcke.fallow.ui.screens.BlockScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BlockActivity : ComponentActivity() {
    private val fallow get() = application as FallowApplication
    private val toaster = Toaster()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Content() }
        lifecycleScope.launch { closeWhenAllowed() }
    }

    override fun onStop() {
        super.onStop()
        val isScreenOn = getSystemService(PowerManager::class.java).isInteractive
        if (isChangingConfigurations || !isScreenOn) return
        val block = fallow.blocker.shown.value
        if (block != null && !isFinishing) countWalkAway(block)
        close()
    }

    @Composable
    private fun Content() {
        val block by fallow.blocker.shown.collectAsStateWithLifecycle()
        val config by fallow.hub.config.collectAsStateWithLifecycle()
        val navigator = remember { Navigator(open = {}, back = ::leave) }
        BackHandler { leave() }
        FallowTheme(config.preferences.appearance) {
            CompositionLocalProvider(
                LocalHub provides fallow.hub,
                LocalNavigator provides navigator,
                LocalToaster provides toaster,
            ) {
                Box(Modifier.fillMaxSize().background(palette.background)) {
                    block?.let { Block(it) }
                    ToastHost(toaster, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }

    @Composable
    private fun Block(block: ShownBlock) = key(block.foreground.packageName, block.verdict.block.subject) {
        BlockScreen(
            block = block.verdict.block,
            packageName = block.foreground.packageName,
            onGrant = { minutes, useEarnedTime -> grant(block, minutes, useEarnedTime) },
            onLeave = ::leave,
            site = block.foreground.site,
        )
    }

    private fun grant(block: ShownBlock, minutes: Int, useEarnedTime: Boolean) {
        val packageName = block.foreground.packageName
        when (val result = fallow.hub.grant(block.verdict.block, packageName, minutes, useEarnedTime)) {
            is ChangeResult.Refused -> toaster.show(result.reason)
            else -> returnToApp(block)
        }
    }

    private suspend fun closeWhenAllowed() {
        while (true) {
            delay(1_000)
            val block = fallow.blocker.shown.value ?: return close()
            if (block.verdict.block.cause == Cause.ByGuard) continue
            if (fallow.hub.evaluate(block.foreground) is Decision.Allow) return returnToApp(block)
        }
    }

    private fun returnToApp(block: ShownBlock) {
        fallow.blocker.returnTo(block)
        close()
    }

    private fun leave() {
        val block = fallow.blocker.shown.value ?: return close()
        countWalkAway(block)
        fallow.blocker.leave(block)
        close()
    }

    private fun countWalkAway(block: ShownBlock) {
        if (block.verdict.block.cause != Cause.ByGuard) fallow.hub.walkAway(block.foreground.packageName)
    }

    private fun close() {
        fallow.blocker.shown.value = null
        finishAndRemoveTask()
    }
}

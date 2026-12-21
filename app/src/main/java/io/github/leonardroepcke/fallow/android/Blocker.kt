package io.github.leonardroepcke.fallow.android

import android.content.Intent
import android.widget.Toast
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.BlockScope
import io.github.leonardroepcke.fallow.core.Bypass
import io.github.leonardroepcke.fallow.core.Cause
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.Foreground
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Verdict
import io.github.leonardroepcke.fallow.core.guardBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class ShownBlock(val foreground: Foreground, val verdict: Verdict, val isSplit: Boolean)

class Blocker(private val application: FallowApplication) {
    private val media = Media(application)
    private var leftSiteAt = 0L

    val shown = MutableStateFlow<ShownBlock?>(null)

    @Volatile
    var quietUntil = 0L
        private set

    suspend fun show(block: ShownBlock) {
        shown.value = block
        if (block.isSplit) {
            goHome()
            delay(HOME_MILLIS)
        }
        startScreen()
        if (block.verdict.scope == BlockScope.APP) media.pause(block.foreground.packageName)
        if (!canStartScreen()) notifyBlock(block)
    }

    fun showGuard(packageName: String) {
        val block = guardBlock(application.hub.config.value) ?: Decision.Block(
            cause = Cause.ByGuard,
            subject = "guard",
            reason = application.getString(R.string.guard_reason),
            until = null,
            bypass = Bypass.None,
        )
        val foreground = Foreground(packageName, sessionStartedAt = System.currentTimeMillis())
        shown.value = ShownBlock(foreground, Verdict(block, BlockScope.APP), isSplit = false)
        startScreen()
    }

    fun leaveSection(section: ShownBlock) {
        application.guard.value?.goBack()
        application.scope.launch(Dispatchers.Main) {
            Toast.makeText(application, section.verdict.block.reason, Toast.LENGTH_SHORT).show()
        }
    }

    fun closeFloating(packageName: String) {
        application.guard.value?.dismissFloating(packageName)
        media.pause(packageName)
    }

    fun leave(block: ShownBlock) {
        val now = System.currentTimeMillis()
        val guard = application.guard.value
        val triedBefore = now - leftSiteAt < SITE_RETRY_MILLIS
        if (block.verdict.scope == BlockScope.APP || guard == null || triedBefore) {
            quietUntil = now + HOME_MILLIS
            return goHome()
        }
        leftSiteAt = now
        quietUntil = now + SITE_QUIET_MILLIS
        application.scope.launch {
            delay(HOME_MILLIS)
            guard.goBack()
        }
    }

    fun returnTo(block: ShownBlock) {
        if (!block.isSplit) return
        application.packageManager.getLaunchIntentForPackage(block.foreground.packageName)
            ?.let { application.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun goHome() {
        if (application.guard.value?.goHome() == true) return
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { application.startActivity(home) }
    }

    private fun startScreen() {
        val intent = Intent(application, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { application.startActivity(intent) }
    }

    private fun canStartScreen(): Boolean =
        application.guard.value != null || application.hub.access.isGranted(Permission.OVERLAY)

    private fun notifyBlock(block: ShownBlock) = application.notices.warn(
        tag = "block",
        title = application.hub.labelOf(block.foreground.packageName),
        text = block.verdict.block.reason,
    )

    private companion object {
        const val HOME_MILLIS = 400L
        const val SITE_QUIET_MILLIS = 3_000L
        const val SITE_RETRY_MILLIS = 15_000L
    }
}

package io.github.leonardroepcke.fallow.android

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.core.GuardWords
import io.github.leonardroepcke.fallow.core.Screen
import io.github.leonardroepcke.fallow.core.SystemPage
import io.github.leonardroepcke.fallow.core.browserPackages
import io.github.leonardroepcke.fallow.core.guardedPackages
import io.github.leonardroepcke.fallow.core.isGuardedPage
import io.github.leonardroepcke.fallow.core.sectionPackages

interface GuardControls {
    fun goBack(): Boolean
    fun goHome(): Boolean
    fun dismissFloating(packageName: String)
}

class GuardService : AccessibilityService(), GuardControls {
    private val fallow get() = application as FallowApplication
    private val thread = HandlerThread("guard")
    private val handler by lazy { Handler(thread.looper) }
    private val readTask = Runnable { runCatching(::read) }

    private var words: GuardWords? = null
    private var guardedClass: String? = null
    private var guardTries = 0
    private var isReadQueued = false

    @Volatile
    private var contentPackage: String? = null

    override fun onCreate() {
        super.onCreate()
        thread.start()
    }

    override fun onServiceConnected() {
        fallow.guard.value = this
        fallow.hub.refresh()
        queueRead(0)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val source = event.packageName?.toString()
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (source in guardedPackages) guardedClass = event.className?.toString()
                queueRead(WINDOW_DELAY)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> queueRead(WINDOW_DELAY)
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                if (source != null && source == contentPackage) queueRead(CONTENT_DELAY)
        }
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handler.post { words = null }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        thread.quitSafely()
        super.onDestroy()
    }

    override fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    override fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    override fun dismissFloating(packageName: String) {
        appWindows()
            .filter { it.isInPictureInPictureMode }
            .mapNotNull { it.root }
            .filter { it.packageName?.toString() == packageName }
            .forEach { it.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS.id) }
    }

    private fun disconnect() {
        fallow.guard.value = null
        fallow.guardScreen.value = null
        fallow.hub.refresh()
    }

    private fun queueRead(delayMillis: Long) {
        handler.post {
            if (isReadQueued) return@post
            isReadQueued = true
            handler.postDelayed(readTask, delayMillis)
        }
    }

    private fun appWindows(): List<AccessibilityWindowInfo> =
        runCatching { windows }.getOrNull().orEmpty().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }

    private fun read() {
        isReadQueued = false
        val (floating, full) = appWindows().partition { it.isInPictureInPictureMode }
        val ordered = full.sortedByDescending { it.isFocused || it.isActive }
        val roots = ordered.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }
        val packages = roots.mapNotNull { it.packageName?.toString() }.distinct()
        val previous = fallow.guardScreen.value
        val isLocked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (isLocked || roots.isEmpty()) return publish(if (isLocked) Screen(emptyList()) else previous)
        val main = packages.first()
        watchContent(main)
        if (main in guardedPackages && guardPage(main, roots.first())) return publish(Screen(packages))
        if (main !in guardedPackages) guardTries = 0
        val page = readPage(main, roots.first(), previous?.takeIf { it.packages.firstOrNull() == main })
        publish(
            Screen(
                packages = packages,
                site = page.site,
                section = page.section,
                isSplit = packages.size > 1 && ordered.count(::isPartOfScreen) > 1,
                floating = floating.mapNotNull { it.root?.packageName?.toString() },
            ),
        )
    }

    private fun publish(screen: Screen?) {
        fallow.guardScreen.value = screen
    }

    private fun isPartOfScreen(window: AccessibilityWindowInfo): Boolean {
        val bounds = Rect().also(window::getBoundsInScreen)
        val metrics = resources.displayMetrics
        val area = bounds.width().toLong() * bounds.height()
        return area < metrics.widthPixels.toLong() * metrics.heightPixels * 3 / 4
    }

    private fun watchContent(packageName: String) {
        if (packageName == contentPackage) return
        contentPackage = packageName
        val needsContent = packageName in browserPackages || packageName in sectionPackages || packageName in guardedPackages
        val content = if (needsContent) AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED else 0
        val types = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or content
        val info = serviceInfo ?: return
        if (info.eventTypes != types) serviceInfo = info.apply { eventTypes = types }
    }

    private fun guardPage(packageName: String, root: AccessibilityNodeInfo): Boolean {
        if (!fallow.hub.isStrictNow()) return false
        val page = SystemPage(packageName, guardedClass, readTexts(root))
        val known = words ?: guardWords(this).also { words = it }
        if (!isGuardedPage(page, known, fallow.hub.isGranting())) {
            guardTries = 0
            return false
        }
        guardTries += 1
        if (guardTries > MAX_BACKS) goHome() else goBack()
        fallow.blocker.showGuard(packageName)
        queueRead(GUARD_DELAY)
        return true
    }

    private companion object {
        const val WINDOW_DELAY = 50L
        const val CONTENT_DELAY = 500L
        const val GUARD_DELAY = 600L
        const val MAX_BACKS = 2
    }
}

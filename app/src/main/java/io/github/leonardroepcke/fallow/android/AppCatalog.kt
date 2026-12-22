package io.github.leonardroepcke.fallow.android

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ResolveInfo
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import io.github.leonardroepcke.fallow.core.AppCategory
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.categoryOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val systemPackages = setOf(
    "android",
    "com.android.systemui",
    "com.android.settings",
    "com.android.phone",
    "com.android.server.telecom",
    "com.android.incallui",
    "com.samsung.android.incallui",
    "com.android.emergency",
    "com.android.permissioncontroller",
    "com.google.android.permissioncontroller",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
)

class AppCatalog(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val currentApps = MutableStateFlow(emptyList<AppInfo>())

    @Volatile
    private var essentials: Set<String>? = null
    private var watcher: PackageWatcher? = null

    val apps: StateFlow<List<AppInfo>> = currentApps.asStateFlow()

    fun start(scope: CoroutineScope) {
        if (watcher != null) return
        val created = PackageWatcher { scope.launch { reload() } }
        watcher = created
        appContext.getSystemService(LauncherApps::class.java)
            .registerCallback(created, Handler(Looper.getMainLooper()))
        scope.launch { reload() }
    }

    suspend fun reload(): List<AppInfo> = withContext(Dispatchers.IO) {
        essentials = findEssentials()
        loadApps().also { currentApps.value = it }
    }

    fun installedLabel(packageName: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString().trim()
    }.getOrNull()?.ifEmpty { null } ?: packageName

    fun essentialPackages(): Set<String> = essentials ?: findEssentials().also { essentials = it }

    private fun loadApps(): List<AppInfo> {
        val launchers = homePackages()
        val essential = essentialPackages()
        val activities = resolve(mainIntent(Intent.CATEGORY_LAUNCHER)) + homeActivities()
        return activities
            .distinctBy { it.activityInfo.packageName }
            .map { appInfo(it, launchers, essential) }
            .sortedBy { it.label.lowercase() }
    }

    private fun appInfo(activity: ResolveInfo, launchers: Set<String>, essential: Set<String>): AppInfo {
        val packageName = activity.activityInfo.packageName
        return AppInfo(
            packageName = packageName,
            label = activity.loadLabel(packageManager).toString().trim().ifEmpty { packageName },
            category = categoryOf(packageName, declaredCategory(activity.activityInfo.applicationInfo.category)),
            isLauncher = packageName in launchers,
            isEssential = packageName in essential,
        )
    }

    private fun findEssentials(): Set<String> {
        val dialer = appContext.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val keyboards = appContext.getSystemService(InputMethodManager::class.java)
            ?.inputMethodList.orEmpty().map { it.packageName }
        val settings = packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
        return systemPackages + homePackages() + keyboards + listOfNotNull(appContext.packageName, dialer, settings)
    }

    private fun homePackages(): Set<String> = homeActivities().map { it.activityInfo.packageName }.toSet()

    private fun homeActivities(): List<ResolveInfo> = resolve(
        mainIntent(Intent.CATEGORY_HOME)
    ).filter { it.priority >= 0 }

    private fun resolve(intent: Intent): List<ResolveInfo> = packageManager.queryIntentActivities(intent, 0)

    private fun mainIntent(category: String): Intent = Intent(Intent.ACTION_MAIN).addCategory(category)
}

private fun declaredCategory(category: Int): AppCategory = when (category) {
    ApplicationInfo.CATEGORY_GAME -> AppCategory.GAME
    ApplicationInfo.CATEGORY_AUDIO -> AppCategory.MUSIC
    ApplicationInfo.CATEGORY_VIDEO -> AppCategory.VIDEO
    ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
    ApplicationInfo.CATEGORY_NEWS -> AppCategory.NEWS
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
    else -> AppCategory.OTHER
}

private class PackageWatcher(private val onChange: () -> Unit) : LauncherApps.Callback() {
    override fun onPackageAdded(packageName: String, user: UserHandle) = onChange()
    override fun onPackageRemoved(packageName: String, user: UserHandle) = onChange()
    override fun onPackageChanged(packageName: String, user: UserHandle) = onChange()
    override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = onChange()
    override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = onChange()
}

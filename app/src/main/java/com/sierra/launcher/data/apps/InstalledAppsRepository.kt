package com.sierra.launcher.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.Normalizer

data class InstalledApp(
    val label: String,
    val sortKey: String,
    val sectionKey: Char, // 'a'..'z' or '#'
    val packageName: String,
    val activityName: String,
    val userHandle: UserHandle,
    val userSerialNumber: Long,
    val isWorkProfileApp: Boolean
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)
}

class InstalledAppsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)
    private val userManager = appContext.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _appsFlow = MutableStateFlow<List<InstalledApp>>(emptyList())
    val appsFlow: StateFlow<List<InstalledApp>> = _appsFlow.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = refreshAsync()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = refreshAsync()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = refreshAsync()
        override fun onPackagesAvailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean
        ) = refreshAsync()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean
        ) = refreshAsync()
    }

    init {
        runCatching {
            launcherApps?.registerCallback(callback, Handler(Looper.getMainLooper()))
        }
        refreshAsync()
    }

    fun refreshAsync() {
        scope.launch {
            _appsFlow.value = queryInstalledApps()
        }
    }

    suspend fun getAppsSnapshot(): List<InstalledApp> {
        val current = _appsFlow.value
        if (current.isNotEmpty()) return current
        val queried = queryInstalledApps()
        _appsFlow.value = queried
        return queried
    }

    private fun queryInstalledApps(): List<InstalledApp> {
        val la = launcherApps ?: return emptyList()
        val um = userManager
        val selfPackage = appContext.packageName
        val primaryUser = Process.myUserHandle()
        val profiles = um?.userProfiles?.takeIf { it.isNotEmpty() } ?: listOf(primaryUser)

        val results = mutableListOf<InstalledApp>()
        for (user in profiles) {
            val serial = um?.getSerialNumberForUser(user) ?: 0L
            val isWork = user != primaryUser
            val activities = runCatching { la.getActivityList(null, user) }.getOrDefault(emptyList())
            for (info in activities) {
                val pkg = info.componentName.packageName
                if (pkg == selfPackage) continue
                val rawLabel = info.label?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val displayLabel = if (isWork) "$rawLabel (work)" else rawLabel
                val normalized = normalizeForSort(rawLabel)
                val firstChar = normalized.firstOrNull()
                val section = if (firstChar != null && firstChar in 'a'..'z') firstChar else '#'
                results.add(
                    InstalledApp(
                        label = displayLabel,
                        sortKey = normalized,
                        sectionKey = section,
                        packageName = pkg,
                        activityName = info.componentName.className,
                        userHandle = user,
                        userSerialNumber = serial,
                        isWorkProfileApp = isWork
                    )
                )
            }
        }

        return results.sortedWith(
            compareBy<InstalledApp>(
                { if (it.sectionKey == '#') 0 else 1 },
                { it.sortKey },
                { it.packageName }
            )
        )
    }

    fun launchShortcut(
        packageName: String,
        activityName: String?,
        userSerialNumber: Long
    ): Boolean {
        val la = launcherApps
        val um = userManager
        val targetUser = um?.getUserForSerialNumber(userSerialNumber) ?: Process.myUserHandle()

        if (la != null) {
            if (!activityName.isNullOrBlank()) {
                val cn = ComponentName(packageName, activityName)
                val launched = runCatching {
                    la.startMainActivity(cn, targetUser, null, null)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
            // Fallback: resolve current main launcher activity for packageName
            val match = runCatching { la.getActivityList(packageName, targetUser).firstOrNull() }.getOrNull()
            if (match != null) {
                val launched = runCatching {
                    la.startMainActivity(match.componentName, targetUser, null, null)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }

        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                appContext.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }

        Toast.makeText(appContext, "App not installed: $packageName", Toast.LENGTH_SHORT).show()
        return false
    }

    fun launchPackage(packageName: String): Boolean {
        return launchShortcut(packageName, null, 0L)
    }

    fun openAppInfo(app: InstalledApp) {
        runCatching {
            launcherApps?.startAppDetailsActivity(app.componentName, app.userHandle, null, null)
        }
    }

    fun openClockOrAlarms() {
        val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching {
            appContext.startActivity(alarmIntent)
            true
        }.getOrDefault(false)
        if (started) return

        // Fallback to common system clock packages
        val clockCandidates = listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock"
        )
        for (pkg in clockCandidates) {
            val intent = appContext.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { appContext.startActivity(intent); true }.getOrDefault(false)) {
                    return
                }
            }
        }
        val anyClock = _appsFlow.value.firstOrNull {
            it.sortKey.contains("clock") || it.sortKey.contains("alarm")
        }
        if (anyClock != null) {
            launchShortcut(anyClock.packageName, anyClock.activityName, anyClock.userSerialNumber)
        } else {
            Toast.makeText(appContext, "No Clock app found", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        val INDEX_SECTIONS: List<Char> = listOf('#') + ('a'..'z').toList()

        fun normalizeForSort(input: String): String {
            val decomposed = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
            return decomposed
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .lowercase()
        }
    }
}

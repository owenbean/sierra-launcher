package com.sierra.launcher.data.seed

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.apps.InstalledAppsRepository
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileIds
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.SierraDao
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.TriggerCombineMode
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.TriggerType
import com.sierra.launcher.data.prefs.LauncherPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DatabaseSeeder(
    private val context: Context,
    private val dao: SierraDao,
    private val preferences: LauncherPreferences,
    private val appsRepository: InstalledAppsRepository
) {

    suspend fun seedIfNeeded() = withContext(Dispatchers.IO) {
        val prefs = preferences.getSnapshot()
        if (prefs.isDatabaseSeeded && dao.getProfileCount() > 0) return@withContext

        if (dao.getProfileCount() > 0) {
            preferences.markDatabaseSeeded()
            return@withContext
        }

        val installed = appsRepository.getAppsSnapshot()

        // 1. Create Seeded Reusable Menu Library
        val seededMenus = listOf(
            MenuEntity(id = MenuIds.HOME, title = "home", type = MenuType.SHORTCUT_LIST),
            MenuEntity(id = MenuIds.MEDIA, title = "media", type = MenuType.SHORTCUT_LIST),
            MenuEntity(id = MenuIds.WORK, title = "work", type = MenuType.SHORTCUT_LIST),
            MenuEntity(id = MenuIds.SLEEP, title = "sleep", type = MenuType.SHORTCUT_LIST),
            MenuEntity(id = MenuIds.CALENDAR, title = "calendar", type = MenuType.WIDGET_PAGE),
            MenuEntity(
                id = MenuIds.ALL_APPS,
                title = "all apps",
                type = MenuType.ALL_APPS,
                isSystemSingleton = true
            )
        )
        dao.upsertMenus(seededMenus)

        // Resolve device apps intelligently for each menu
        val messagesApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            keywords = listOf("messages", "messaging", "sms", "chat")
        )
        val browserApp = findApp(
            installed,
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            keywords = listOf("chrome", "browser", "firefox", "brave", "edge")
        )
        val cameraApp = findApp(
            installed,
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            keywords = listOf("camera")
        )
        val mapsApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS),
            keywords = listOf("maps", "navigation")
        )
        val photosApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            keywords = listOf("photos", "gallery")
        )
        val phoneApp = findApp(
            installed,
            Intent(Intent.ACTION_DIAL),
            keywords = listOf("phone", "dialer")
        )
        val clockApp = findApp(
            installed,
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            keywords = listOf("clock", "alarm")
        )
        val calendarApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            keywords = listOf("calendar")
        )
        val mailApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
            keywords = listOf("gmail", "mail", "outlook", "proton")
        )
        val filesApp = findApp(
            installed,
            null,
            keywords = listOf("docs", "drive", "files", "documents")
        )
        val contactsApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
            keywords = listOf("contacts")
        )
        val podcastApp = findApp(
            installed,
            null,
            keywords = listOf("podcast", "pocket casts", "antenna", "castbox")
        )
        val musicApp = findApp(
            installed,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            keywords = listOf("spotify", "youtube music", "music", "tidal", "pandora", "audio")
        )
        val videoApp = findApp(
            installed,
            null,
            keywords = listOf("youtube", "plex", "vlc", "netflix", "video")
        )
        val booksOrRecorderApp = findApp(
            installed,
            null,
            keywords = listOf("audible", "kindle", "books", "recorder", "sound")
        )
        val settingsApp = findApp(
            installed,
            Intent(Settings.ACTION_SETTINGS),
            keywords = listOf("settings")
        )

        // Populate Home Menu shortcuts
        val homeShortcuts = buildShortcutList(
            MenuIds.HOME,
            listOf(
                "messages" to messagesApp,
                "browser" to browserApp,
                "camera" to cameraApp,
                "maps" to mapsApp,
                "photos" to photosApp,
                "phone" to phoneApp
            ),
            fallbackApps = installed
        )
        dao.insertShortcuts(homeShortcuts)

        // Populate Media Menu shortcuts
        val mediaShortcuts = buildShortcutList(
            MenuIds.MEDIA,
            listOf(
                "podcasts" to podcastApp,
                "music" to musicApp,
                "video" to (videoApp ?: photosApp),
                "audiobooks" to booksOrRecorderApp
            ),
            fallbackApps = listOfNotNull(musicApp, videoApp, browserApp, photosApp) + installed,
            maxFallbackCount = 3
        )
        dao.insertShortcuts(mediaShortcuts)

        // Populate Work Menu shortcuts
        val workShortcuts = buildShortcutList(
            MenuIds.WORK,
            listOf(
                "work mail" to mailApp,
                "calendar" to calendarApp,
                "docs" to filesApp,
                "browser" to browserApp,
                "contacts" to contactsApp
            ),
            fallbackApps = installed
        )
        dao.insertShortcuts(workShortcuts)

        // Populate Sleep Menu shortcuts
        val sleepShortcuts = buildShortcutList(
            MenuIds.SLEEP,
            listOf(
                "alarm" to clockApp,
                "phone" to phoneApp
            ),
            fallbackApps = listOfNotNull(clockApp, phoneApp, settingsApp) + installed,
            maxFallbackCount = 2
        )
        dao.insertShortcuts(sleepShortcuts)

        // 2. Seed Built-In Profiles (Priority: Sleep (0) > Work (1) > Default (999))
        val profiles = listOf(
            ProfileEntity(
                id = ProfileIds.SLEEP,
                name = "Sleep",
                themePreset = ThemePreset.OLED_BW,
                priorityRank = 0,
                isBuiltIn = true,
                isEnabled = true,
                combineMode = TriggerCombineMode.ANY,
                forcePureOledBlack = true
            ),
            ProfileEntity(
                id = ProfileIds.WORK,
                name = "Work",
                themePreset = ThemePreset.TEAL_CYAN,
                priorityRank = 1,
                isBuiltIn = true,
                isEnabled = true,
                combineMode = TriggerCombineMode.ANY,
                forcePureOledBlack = false
            ),
            ProfileEntity(
                id = ProfileIds.DEFAULT,
                name = "Default",
                themePreset = ThemePreset.ZUNE_MAGENTA_ORANGE,
                priorityRank = ProfileIds.DEFAULT_PRIORITY_RANK,
                isBuiltIn = true,
                isEnabled = true,
                combineMode = TriggerCombineMode.ANY,
                forcePureOledBlack = false
            )
        )
        dao.upsertProfiles(profiles)

        // 3. Assign Left-to-Right Menu Strips to Profiles
        // Default: home (★) -> media -> calendar -> all apps
        dao.saveProfileMenuSlots(
            ProfileIds.DEFAULT,
            listOf(
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.HOME, 0, isPrimaryLanding = true),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.MEDIA, 1, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.CALENDAR, 2, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.ALL_APPS, 3, isPrimaryLanding = false)
            )
        )

        // Work: work (★) -> calendar -> all apps (shares calendar & all_apps!)
        dao.saveProfileMenuSlots(
            ProfileIds.WORK,
            listOf(
                ProfileMenuSlotEntity(ProfileIds.WORK, MenuIds.WORK, 0, isPrimaryLanding = true),
                ProfileMenuSlotEntity(ProfileIds.WORK, MenuIds.CALENDAR, 1, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.WORK, MenuIds.ALL_APPS, 2, isPrimaryLanding = false)
            )
        )

        // Sleep: sleep (★) -> all apps
        dao.saveProfileMenuSlots(
            ProfileIds.SLEEP,
            listOf(
                ProfileMenuSlotEntity(ProfileIds.SLEEP, MenuIds.SLEEP, 0, isPrimaryLanding = true),
                ProfileMenuSlotEntity(ProfileIds.SLEEP, MenuIds.ALL_APPS, 1, isPrimaryLanding = false)
            )
        )

        // 4. Seed Contextual Triggers
        // Sleep: Active daily 11:00 PM (1380) – 6:30 AM (390)
        dao.upsertTriggerRule(
            TriggerRuleEntity(
                profileId = ProfileIds.SLEEP,
                type = TriggerType.TIME_SCHEDULE,
                isEnabled = true,
                startMinuteOfDay = 23 * 60,
                endMinuteOfDay = 6 * 60 + 30,
                daysOfWeekMask = TriggerRuleEntity.ALL_DAYS_MASK
            )
        )

        // Work: Pre-configured placeholder Wi-Fi SSID rule (enabled by user once SSID & JIT Location set)
        dao.upsertTriggerRule(
            TriggerRuleEntity(
                profileId = ProfileIds.WORK,
                type = TriggerType.WIFI_SSID,
                isEnabled = false,
                wifiSsid = "office-wifi"
            )
        )

        preferences.markDatabaseSeeded()
    }

    private fun findApp(
        installed: List<InstalledApp>,
        intent: Intent?,
        keywords: List<String>
    ): InstalledApp? {
        if (intent != null) {
            val resolvedPkg = runCatching {
                context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            }.getOrNull()
            if (!resolvedPkg.isNullOrBlank() && resolvedPkg != "android") {
                installed.firstOrNull { it.packageName == resolvedPkg }?.let { return it }
            }
        }
        for (kw in keywords) {
            installed.firstOrNull {
                it.sortKey == kw || it.sortKey.contains(kw) || it.packageName.lowercase().contains(kw)
            }?.let { return it }
        }
        return null
    }

    private fun buildShortcutList(
        menuId: String,
        preferred: List<Pair<String, InstalledApp?>>,
        fallbackApps: List<InstalledApp>,
        maxFallbackCount: Int = 4
    ): List<MenuShortcutEntity> {
        val usedPackages = mutableSetOf<String>()
        val result = mutableListOf<MenuShortcutEntity>()

        for ((label, app) in preferred) {
            if (app != null && usedPackages.add("${app.packageName}:${app.userSerialNumber}")) {
                result.add(
                    MenuShortcutEntity(
                        menuId = menuId,
                        customLabel = label,
                        packageName = app.packageName,
                        activityName = app.activityName,
                        userSerialNumber = app.userSerialNumber,
                        sortOrder = result.size
                    )
                )
            }
        }

        if (result.isEmpty()) {
            for (app in fallbackApps) {
                if (result.size >= maxFallbackCount) break
                if (usedPackages.add("${app.packageName}:${app.userSerialNumber}")) {
                    result.add(
                        MenuShortcutEntity(
                            menuId = menuId,
                            customLabel = app.label.lowercase(),
                            packageName = app.packageName,
                            activityName = app.activityName,
                            userSerialNumber = app.userSerialNumber,
                            sortOrder = result.size
                        )
                    )
                }
            }
        }
        return result
    }
}

package com.sierra.launcher.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sierra.launcher.SierraContainer
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileIds
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.TriggerCombineMode
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.prefs.TemperatureUnitPref
import com.sierra.launcher.data.wallpaper.WallpaperAssignScope
import com.sierra.launcher.data.weather.GeocodedCity
import com.sierra.launcher.domain.context.BtDeviceIdentifier
import com.sierra.launcher.domain.engine.LauncherDomainState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class LauncherViewModel(
    private val container: SierraContainer
) : ViewModel() {

    val domainState: StateFlow<LauncherDomainState> =
        container.activeLauncherStateUseCase.stateFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LauncherDomainState()
        )

    val installedApps: StateFlow<List<InstalledApp>> = container.appsRepository.appsFlow

    private val _weatherStatusMessage = MutableStateFlow<String?>(null)
    val weatherStatusMessage: StateFlow<String?> = _weatherStatusMessage.asStateFlow()

    private val _bondedBluetoothDevices = MutableStateFlow<List<BtDeviceIdentifier>>(emptyList())
    val bondedBluetoothDevices: StateFlow<List<BtDeviceIdentifier>> = _bondedBluetoothDevices.asStateFlow()

    init {
        viewModelScope.launch {
            container.databaseSeeder.seedIfNeeded()
            refreshBondedBluetoothDevices()
            container.weatherRepository.refreshIfNeeded(force = false)
        }
    }

    fun onLauncherResumed() {
        container.contextMonitor.refreshNow()
        refreshBondedBluetoothDevices()
        viewModelScope.launch {
            container.weatherRepository.refreshIfNeeded(force = false)
        }
    }

    fun refreshBondedBluetoothDevices() {
        _bondedBluetoothDevices.value = container.contextMonitor.getBondedBluetoothDevices()
    }

    // --- App & System Launches ---

    fun launchShortcut(shortcut: MenuShortcutEntity) {
        container.appsRepository.launchShortcut(
            packageName = shortcut.packageName,
            activityName = shortcut.activityName,
            userSerialNumber = shortcut.userSerialNumber
        )
    }

    fun launchApp(app: InstalledApp) {
        container.appsRepository.launchShortcut(
            packageName = app.packageName,
            activityName = app.activityName,
            userSerialNumber = app.userSerialNumber
        )
    }

    fun openAppInfo(app: InstalledApp) {
        container.appsRepository.openAppInfo(app)
    }

    fun openClockOrAlarms() {
        container.appsRepository.openClockOrAlarms()
    }

    fun launchConfiguredWeatherApp(): Boolean {
        val pkg = domainState.value.prefs.weatherTargetAppPackage
        if (pkg.isNullOrBlank()) return false
        return container.appsRepository.launchPackage(pkg)
    }

    // --- Profile Overrides & Management ---

    fun selectManualOverride(targetProfile: ProfileEntity) {
        val currentAutoId = domainState.value.autoProfile?.id ?: ProfileIds.DEFAULT
        viewModelScope.launch {
            container.preferences.setManualOverride(
                overrideProfileId = targetProfile.id,
                currentAutoProfileId = currentAutoId
            )
        }
    }

    fun clearManualOverride() {
        viewModelScope.launch {
            container.preferences.clearManualOverride()
        }
    }

    fun createProfile(name: String, preset: ThemePreset, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val all = container.dao.getAllProfilesSnapshot()
            val nonDefaultCount = all.count { it.id != ProfileIds.DEFAULT }
            val newId = "profile_${UUID.randomUUID()}"
            val newProfile = ProfileEntity(
                id = newId,
                name = name.trim(),
                themePreset = preset,
                priorityRank = nonDefaultCount,
                isBuiltIn = false,
                isEnabled = true,
                combineMode = TriggerCombineMode.ANY,
                forcePureOledBlack = preset == ThemePreset.OLED_BW
            )
            container.dao.upsertProfile(newProfile)

            // Create a dedicated home shortcut menu for the new profile + attach All Apps
            val dedicatedMenuId = "menu_${UUID.randomUUID()}"
            val dedicatedMenu = MenuEntity(
                id = dedicatedMenuId,
                title = "home",
                type = MenuType.SHORTCUT_LIST
            )
            container.dao.upsertMenu(dedicatedMenu)
            container.dao.saveProfileMenuSlots(
                profileId = newId,
                requestedSlots = listOf(
                    ProfileMenuSlotEntity(newId, dedicatedMenuId, 0, isPrimaryLanding = true),
                    ProfileMenuSlotEntity(newId, MenuIds.ALL_APPS, 1, isPrimaryLanding = false)
                )
            )
            onCreated(newId)
        }
    }

    fun updateProfile(profile: ProfileEntity) {
        viewModelScope.launch {
            container.dao.upsertProfile(profile)
        }
    }

    fun deleteProfile(profileId: String) {
        if (profileId == ProfileIds.DEFAULT) return
        viewModelScope.launch {
            if (domainState.value.prefs.manualOverrideProfileId == profileId) {
                container.preferences.clearManualOverride()
            }
            container.dao.deleteCustomProfile(profileId)
            val remainingIds = container.dao.getAllProfilesSnapshot()
                .filter { it.id != ProfileIds.DEFAULT }
                .sortedBy { it.priorityRank }
                .map { it.id }
            container.dao.updateProfilePriorities(remainingIds)
            container.wallpaperManager.pruneOrphanedWallpapers()
        }
    }

    fun moveProfilePriority(profile: ProfileEntity, directionDelta: Int) {
        if (profile.id == ProfileIds.DEFAULT) return
        viewModelScope.launch {
            val nonDefault = container.dao.getAllProfilesSnapshot()
                .filter { it.id != ProfileIds.DEFAULT }
                .sortedBy { it.priorityRank }
                .map { it.id }
                .toMutableList()
            val idx = nonDefault.indexOf(profile.id)
            val targetIdx = idx + directionDelta
            if (idx >= 0 && targetIdx in nonDefault.indices) {
                nonDefault.removeAt(idx)
                nonDefault.add(targetIdx, profile.id)
                container.dao.updateProfilePriorities(nonDefault)
            }
        }
    }

    fun saveProfileMenuSlots(profileId: String, slots: List<ProfileMenuSlotEntity>) {
        viewModelScope.launch {
            container.dao.saveProfileMenuSlots(profileId, slots)
            container.wallpaperManager.pruneOrphanedWallpapers()
        }
    }

    // --- Reusable Menus & Widgets ---

    fun createMenu(title: String, type: MenuType, attachToProfileId: String?) {
        if (type == MenuType.ALL_APPS) return
        viewModelScope.launch {
            val menuId = "menu_${UUID.randomUUID()}"
            val menu = MenuEntity(
                id = menuId,
                title = title.trim(),
                type = type
            )
            container.dao.upsertMenu(menu)
            if (attachToProfileId != null) {
                val current = container.dao.getSlotsForProfile(attachToProfileId).toMutableList()
                val allAppsIdx = current.indexOfFirst { it.menuId == MenuIds.ALL_APPS }
                val insertIdx = if (allAppsIdx >= 0) allAppsIdx else current.size
                current.add(
                    insertIdx,
                    ProfileMenuSlotEntity(
                        profileId = attachToProfileId,
                        menuId = menuId,
                        sortOrder = insertIdx,
                        isPrimaryLanding = false
                    )
                )
                container.dao.saveProfileMenuSlots(attachToProfileId, current)
            }
        }
    }

    fun updateMenu(menu: MenuEntity) {
        viewModelScope.launch {
            container.dao.upsertMenu(menu)
        }
    }

    fun duplicateMenu(menu: MenuEntity) {
        viewModelScope.launch {
            container.dao.duplicateMenu(menu.id, "${menu.title} copy")
        }
    }

    fun deleteMenu(menuId: String) {
        viewModelScope.launch {
            val existing = container.dao.getMenuById(menuId)
            existing?.appWidgetId?.let { widgetId ->
                runCatching { container.widgetHost.deleteAppWidgetId(widgetId) }
            }
            container.dao.deleteMenuSafely(menuId)
            container.wallpaperManager.pruneOrphanedWallpapers()
        }
    }

    fun saveBoundWidgetForMenu(menuId: String, appWidgetId: Int, providerComponent: String) {
        viewModelScope.launch {
            val existing = container.dao.getMenuById(menuId) ?: return@launch
            val oldWidgetId = existing.appWidgetId
            if (oldWidgetId != null && oldWidgetId != appWidgetId) {
                runCatching { container.widgetHost.deleteAppWidgetId(oldWidgetId) }
            }
            container.dao.upsertMenu(
                existing.copy(
                    appWidgetId = appWidgetId,
                    widgetProvider = providerComponent
                )
            )
        }
    }

    // --- Shortcuts ---

    fun addShortcutToMenu(menu: MenuEntity, app: InstalledApp) {
        if (menu.type != MenuType.SHORTCUT_LIST) return
        viewModelScope.launch {
            val current = container.dao.getShortcutsForMenu(menu.id)
            container.dao.insertShortcut(
                MenuShortcutEntity(
                    menuId = menu.id,
                    customLabel = app.label,
                    packageName = app.packageName,
                    activityName = app.activityName,
                    userSerialNumber = app.userSerialNumber,
                    sortOrder = current.size
                )
            )
        }
    }

    fun updateShortcut(shortcut: MenuShortcutEntity) {
        viewModelScope.launch {
            container.dao.updateShortcut(shortcut)
        }
    }

    fun moveShortcut(shortcut: MenuShortcutEntity, delta: Int) {
        viewModelScope.launch {
            val list = container.dao.getShortcutsForMenu(shortcut.menuId).toMutableList()
            val idx = list.indexOfFirst { it.id == shortcut.id }
            val targetIdx = idx + delta
            if (idx >= 0 && targetIdx in list.indices) {
                val item = list.removeAt(idx)
                list.add(targetIdx, item)
                container.dao.reorderMenuShortcuts(shortcut.menuId, list.map { it.id })
            }
        }
    }

    fun deleteShortcut(shortcut: MenuShortcutEntity) {
        viewModelScope.launch {
            container.dao.deleteShortcut(shortcut.id)
            val remaining = container.dao.getShortcutsForMenu(shortcut.menuId)
            container.dao.reorderMenuShortcuts(shortcut.menuId, remaining.map { it.id })
        }
    }

    // --- Triggers ---

    fun saveTriggerRule(rule: TriggerRuleEntity) {
        viewModelScope.launch {
            container.dao.upsertTriggerRule(rule)
        }
    }

    fun deleteTriggerRule(ruleId: Long) {
        viewModelScope.launch {
            container.dao.deleteTriggerRule(ruleId)
        }
    }

    // --- Wallpapers ---

    fun importAndAssignMediaWallpaper(
        uri: Uri,
        scope: WallpaperAssignScope,
        profileId: String,
        menuId: String?
    ) {
        viewModelScope.launch {
            val asset = container.wallpaperManager.importMediaWallpaper(uri)
            if (asset != null) {
                container.wallpaperManager.assignWallpaper(
                    scope = scope,
                    profileId = profileId,
                    menuId = menuId,
                    wallpaperId = asset.id
                )
            }
        }
    }

    fun assignSystemWallpaper(
        scope: WallpaperAssignScope,
        profileId: String,
        menuId: String?
    ) {
        viewModelScope.launch {
            val asset = container.wallpaperManager.createSystemWallpaperAsset()
            container.wallpaperManager.assignWallpaper(
                scope = scope,
                profileId = profileId,
                menuId = menuId,
                wallpaperId = asset.id
            )
        }
    }

    fun clearWallpaperAtScope(
        scope: WallpaperAssignScope,
        profileId: String,
        menuId: String?
    ) {
        viewModelScope.launch {
            container.wallpaperManager.assignWallpaper(
                scope = scope,
                profileId = profileId,
                menuId = menuId,
                wallpaperId = null
            )
        }
    }

    fun updateWallpaperEffects(wallpaperId: String, scrimAlpha: Float, blurRadiusDp: Float) {
        viewModelScope.launch {
            container.wallpaperManager.updateEffects(wallpaperId, scrimAlpha, blurRadiusDp)
        }
    }

    // --- Preferences & Weather ---

    fun setShowActiveProfileBadge(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setShowActiveProfileBadge(enabled) }
    }

    fun setWrapAroundPivots(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setWrapAroundPivots(enabled) }
    }

    fun setForceLowercaseLabels(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setForceLowercaseLabels(enabled) }
    }

    fun setShowWeatherOnHome(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setShowWeatherOnHome(enabled)
            if (enabled) container.weatherRepository.refreshIfNeeded(force = false)
        }
    }

    fun setShowWeatherInSleepMode(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setShowWeatherInSleepMode(enabled) }
    }

    suspend fun searchWeatherCities(query: String): Result<List<GeocodedCity>> {
        return container.weatherRepository.searchCities(query)
    }

    fun selectManualWeatherCity(city: GeocodedCity) {
        viewModelScope.launch {
            _weatherStatusMessage.value = "updating forecast for ${city.name}..."
            container.preferences.setManualWeatherCity(
                cityLabel = city.displayLabel,
                latitude = city.latitude,
                longitude = city.longitude
            )
            val result = container.weatherRepository.refreshIfNeeded(force = true)
            _weatherStatusMessage.value = if (result.isSuccess) {
                "forecast updated"
            } else {
                "could not fetch forecast: ${result.exceptionOrNull()?.message ?: "offline"}"
            }
        }
    }

    fun activateAutoCoarseWeatherLocation() {
        viewModelScope.launch {
            _weatherStatusMessage.value = "resolving coarse location..."
            val coords = container.weatherRepository.resolveCoarseDeviceCoordinates()
            container.preferences.setAutoWeatherLocationMode(
                cachedLatitude = coords?.first,
                cachedLongitude = coords?.second,
                label = "current location"
            )
            val result = container.weatherRepository.refreshIfNeeded(force = true)
            _weatherStatusMessage.value = if (result.isSuccess) {
                "forecast updated for current location"
            } else {
                "location or network unavailable — check location services"
            }
        }
    }

    fun setTemperatureUnitPref(pref: TemperatureUnitPref) {
        viewModelScope.launch {
            container.preferences.setTemperatureUnitPref(pref)
            container.weatherRepository.refreshIfNeeded(force = true)
        }
    }

    fun setWeatherTargetApp(packageName: String?) {
        viewModelScope.launch {
            container.preferences.setWeatherTargetAppPackage(packageName)
        }
    }

    fun refreshWeatherNow() {
        viewModelScope.launch {
            _weatherStatusMessage.value = "refreshing forecast..."
            val res = container.weatherRepository.refreshIfNeeded(force = true)
            _weatherStatusMessage.value = if (res.isSuccess) {
                "forecast up to date"
            } else {
                "refresh failed: ${res.exceptionOrNull()?.message ?: "network error"}"
            }
        }
    }

    companion object {
        fun factory(container: SierraContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LauncherViewModel(container) as T
                }
            }
        }
    }
}

package com.sierra.launcher.domain.engine

import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.SierraDao
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.prefs.LauncherPreferences
import com.sierra.launcher.data.prefs.LauncherPrefsState
import com.sierra.launcher.data.weather.WeatherDisplayState
import com.sierra.launcher.domain.context.ContextSignalMonitor
import com.sierra.launcher.domain.context.ContextSnapshot
import com.sierra.launcher.domain.wallpaper.ResolvedWallpaper
import com.sierra.launcher.domain.wallpaper.WallpaperResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach

data class ResolvedMenuSlot(
    val slot: ProfileMenuSlotEntity,
    val menu: MenuEntity,
    val shortcuts: List<MenuShortcutEntity>,
    val resolvedWallpaper: ResolvedWallpaper
)

data class LauncherDomainState(
    val isReady: Boolean = false,
    val activeProfile: ProfileEntity? = null,
    val autoProfile: ProfileEntity? = null,
    val isManualOverrideActive: Boolean = false,
    val activeBadgeText: String = "default",
    val activeMenus: List<ResolvedMenuSlot> = emptyList(),
    val primaryLandingIndex: Int = 0,
    val allProfiles: List<ProfileEntity> = emptyList(),
    val allMenus: List<MenuEntity> = emptyList(),
    val slotsByProfileId: Map<String, List<ProfileMenuSlotEntity>> = emptyMap(),
    val shortcutsByMenuId: Map<String, List<MenuShortcutEntity>> = emptyMap(),
    val triggersByProfileId: Map<String, List<TriggerRuleEntity>> = emptyMap(),
    val wallpapersById: Map<String, WallpaperAssetEntity> = emptyMap(),
    val contextSnapshot: ContextSnapshot = ContextSnapshot(),
    val prefs: LauncherPrefsState = LauncherPrefsState(),
    val weather: WeatherDisplayState? = null,
    val shouldClearOverrideEffect: Boolean = false
)

class ActiveLauncherStateUseCase(
    private val dao: SierraDao,
    private val preferences: LauncherPreferences,
    private val contextMonitor: ContextSignalMonitor
) {

    private data class DbBundle(
        val profiles: List<ProfileEntity>,
        val menus: List<MenuEntity>,
        val slots: List<ProfileMenuSlotEntity>,
        val shortcuts: List<MenuShortcutEntity>,
        val triggers: List<TriggerRuleEntity>,
        val wallpapers: List<WallpaperAssetEntity>
    )

    private val dbBundleFlow: Flow<DbBundle> = combine(
        combine(
            dao.observeProfiles(),
            dao.observeMenus(),
            dao.observeAllProfileMenuSlots()
        ) { profiles, menus, slots -> Triple(profiles, menus, slots) },
        combine(
            dao.observeAllShortcuts(),
            dao.observeAllTriggers(),
            dao.observeAllWallpaperAssets()
        ) { shortcuts, triggers, wallpapers -> Triple(shortcuts, triggers, wallpapers) }
    ) { (profiles, menus, slots), (shortcuts, triggers, wallpapers) ->
        DbBundle(profiles, menus, slots, shortcuts, triggers, wallpapers)
    }

    val stateFlow: Flow<LauncherDomainState> = combine(
        dbBundleFlow,
        contextMonitor.snapshotFlow,
        preferences.stateFlow
    ) { db, context, prefs ->
        if (db.profiles.isEmpty()) {
            return@combine LauncherDomainState(
                isReady = false,
                contextSnapshot = context,
                prefs = prefs
            )
        }

        val menusById = db.menus.associateBy { it.id }
        val slotsByProfile = db.slots.groupBy { it.profileId }
            .mapValues { (_, list) -> list.sortedBy { it.sortOrder } }
        val shortcutsByMenu = db.shortcuts.groupBy { it.menuId }
            .mapValues { (_, list) -> list.sortedBy { it.sortOrder } }
        val triggersByProfile = db.triggers.groupBy { it.profileId }
        val wallpapersById = db.wallpapers.associateBy { it.id }

        val resolution = TriggerEvaluator.resolveEffectiveProfile(
            orderedProfiles = db.profiles,
            triggersByProfileId = triggersByProfile,
            context = context,
            manualOverrideProfileId = prefs.manualOverrideProfileId,
            baselineAutoProfileId = prefs.baselineAutoProfileId
        )

        val activeProfile = resolution.activeProfile
        val rawSlots = slotsByProfile[activeProfile.id].orEmpty()

        val resolvedSlots = if (rawSlots.isNotEmpty()) {
            rawSlots.mapNotNull { slot ->
                val menu = menusById[slot.menuId] ?: return@mapNotNull null
                ResolvedMenuSlot(
                    slot = slot,
                    menu = menu,
                    shortcuts = shortcutsByMenu[menu.id].orEmpty(),
                    resolvedWallpaper = WallpaperResolver.resolve(
                        profile = activeProfile,
                        slot = slot,
                        menu = menu,
                        assetsById = wallpapersById
                    )
                )
            }
        } else {
            // Fallback safety: always surface all_apps if slots haven't hydrated yet
            val fallbackAllApps = menusById[MenuIds.ALL_APPS] ?: MenuEntity(
                id = MenuIds.ALL_APPS,
                title = "all apps",
                type = MenuType.ALL_APPS,
                isSystemSingleton = true
            )
            val fallbackSlot = ProfileMenuSlotEntity(
                profileId = activeProfile.id,
                menuId = fallbackAllApps.id,
                sortOrder = 0,
                isPrimaryLanding = true
            )
            listOf(
                ResolvedMenuSlot(
                    slot = fallbackSlot,
                    menu = fallbackAllApps,
                    shortcuts = emptyList(),
                    resolvedWallpaper = WallpaperResolver.resolve(
                        profile = activeProfile,
                        slot = fallbackSlot,
                        menu = fallbackAllApps,
                        assetsById = wallpapersById
                    )
                )
            )
        }

        val primaryIdx = resolvedSlots.indexOfFirst { it.slot.isPrimaryLanding }
            .takeIf { it >= 0 } ?: 0

        LauncherDomainState(
            isReady = true,
            activeProfile = activeProfile,
            autoProfile = resolution.autoProfile,
            isManualOverrideActive = resolution.isManualOverrideActive,
            activeBadgeText = resolution.badgeText,
            activeMenus = resolvedSlots,
            primaryLandingIndex = primaryIdx,
            allProfiles = db.profiles,
            allMenus = db.menus,
            slotsByProfileId = slotsByProfile,
            shortcutsByMenuId = shortcutsByMenu,
            triggersByProfileId = triggersByProfile,
            wallpapersById = wallpapersById,
            contextSnapshot = context,
            prefs = prefs,
            weather = prefs.cachedWeather?.let(WeatherDisplayState::fromCache),
            shouldClearOverrideEffect = resolution.shouldClearPersistedOverride
        )
    }.onEach { state ->
        if (state.shouldClearOverrideEffect) {
            preferences.clearManualOverride()
        }
    }
}

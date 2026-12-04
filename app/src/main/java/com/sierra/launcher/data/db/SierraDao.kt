package com.sierra.launcher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
interface SierraDao {

    // --- Reactive Streams ---

    @Query("SELECT * FROM profiles ORDER BY priorityRank ASC, name ASC")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM menus ORDER BY title ASC")
    fun observeMenus(): Flow<List<MenuEntity>>

    @Query("SELECT * FROM profile_menu_slots ORDER BY profileId ASC, sortOrder ASC")
    fun observeAllProfileMenuSlots(): Flow<List<ProfileMenuSlotEntity>>

    @Query("SELECT * FROM menu_shortcuts ORDER BY menuId ASC, sortOrder ASC, id ASC")
    fun observeAllShortcuts(): Flow<List<MenuShortcutEntity>>

    @Query("SELECT * FROM trigger_rules ORDER BY profileId ASC, id ASC")
    fun observeAllTriggers(): Flow<List<TriggerRuleEntity>>

    @Query("SELECT * FROM wallpaper_assets")
    fun observeAllWallpaperAssets(): Flow<List<WallpaperAssetEntity>>

    // --- Direct Queries ---

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun getProfileCount(): Int

    @Query("SELECT * FROM profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: String): ProfileEntity?

    @Query("SELECT * FROM profiles ORDER BY priorityRank ASC")
    suspend fun getAllProfilesSnapshot(): List<ProfileEntity>

    @Query("SELECT * FROM menus WHERE id = :menuId LIMIT 1")
    suspend fun getMenuById(menuId: String): MenuEntity?

    @Query("SELECT * FROM menus ORDER BY title ASC")
    suspend fun getAllMenusSnapshot(): List<MenuEntity>

    @Query("SELECT * FROM profile_menu_slots WHERE profileId = :profileId ORDER BY sortOrder ASC")
    suspend fun getSlotsForProfile(profileId: String): List<ProfileMenuSlotEntity>

    @Query("SELECT * FROM profile_menu_slots WHERE menuId = :menuId")
    suspend fun getSlotsForMenu(menuId: String): List<ProfileMenuSlotEntity>

    @Query("SELECT * FROM menu_shortcuts WHERE menuId = :menuId ORDER BY sortOrder ASC, id ASC")
    suspend fun getShortcutsForMenu(menuId: String): List<MenuShortcutEntity>

    @Query("SELECT * FROM wallpaper_assets WHERE id = :wallpaperId LIMIT 1")
    suspend fun getWallpaperAssetById(wallpaperId: String): WallpaperAssetEntity?

    @Query(
        """
        SELECT * FROM wallpaper_assets
        WHERE id NOT IN (SELECT baseWallpaperId FROM profiles WHERE baseWallpaperId IS NOT NULL)
          AND id NOT IN (SELECT defaultWallpaperId FROM menus WHERE defaultWallpaperId IS NOT NULL)
          AND id NOT IN (SELECT overrideWallpaperId FROM profile_menu_slots WHERE overrideWallpaperId IS NOT NULL)
        """
    )
    suspend fun getUnreferencedWallpaperAssets(): List<WallpaperAssetEntity>

    // --- Profile Mutations ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: ProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfiles(profiles: List<ProfileEntity>)

    @Query("DELETE FROM profiles WHERE id = :profileId AND id != 'default'")
    suspend fun deleteCustomProfile(profileId: String)

    @Transaction
    suspend fun updateProfilePriorities(orderedNonDefaultIds: List<String>) {
        val all = getAllProfilesSnapshot().associateBy { it.id }
        orderedNonDefaultIds
            .filter { it != ProfileIds.DEFAULT && all.containsKey(it) }
            .forEachIndexed { index, id ->
                val existing = all.getValue(id)
                if (existing.priorityRank != index) {
                    upsertProfile(existing.copy(priorityRank = index))
                }
            }
        all[ProfileIds.DEFAULT]?.let { def ->
            if (def.priorityRank != ProfileIds.DEFAULT_PRIORITY_RANK) {
                upsertProfile(def.copy(priorityRank = ProfileIds.DEFAULT_PRIORITY_RANK))
            }
        }
    }

    // --- Menu Mutations ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenu(menu: MenuEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenus(menus: List<MenuEntity>)

    @Transaction
    suspend fun deleteMenuSafely(menuId: String) {
        val menu = getMenuById(menuId) ?: return
        if (menu.isSystemSingleton || menu.id == MenuIds.ALL_APPS) return
        val affectedSlots = getSlotsForMenu(menuId)
        deleteMenuInternal(menuId)
        // Re-normalize remaining slots on affected profiles so each still has a valid Primary Landing menu
        affectedSlots.map { it.profileId }.distinct().forEach { profileId ->
            val remaining = getSlotsForProfile(profileId)
            saveProfileMenuSlots(profileId, remaining)
        }
    }

    @Query("DELETE FROM menus WHERE id = :menuId AND isSystemSingleton = 0")
    suspend fun deleteMenuInternal(menuId: String)

    @Transaction
    suspend fun duplicateMenu(sourceMenuId: String, newTitle: String): MenuEntity? {
        val source = getMenuById(sourceMenuId) ?: return null
        if (source.type == MenuType.ALL_APPS || source.isSystemSingleton) return null
        val newId = "menu_${UUID.randomUUID()}"
        val duplicated = source.copy(
            id = newId,
            title = newTitle.trim().ifEmpty { "${source.title} copy" },
            // AppWidget IDs are 1-to-1 bound in Android's AppWidgetHost; cloned widget pages start unbound
            appWidgetId = if (source.type == MenuType.WIDGET_PAGE) null else source.appWidgetId,
            isSystemSingleton = false
        )
        upsertMenu(duplicated)
        if (source.type == MenuType.SHORTCUT_LIST) {
            val shortcuts = getShortcutsForMenu(sourceMenuId)
            shortcuts.forEachIndexed { idx, shortcut ->
                insertShortcut(
                    shortcut.copy(
                        id = 0L,
                        menuId = newId,
                        sortOrder = idx
                    )
                )
            }
        }
        return duplicated
    }

    // --- Profile <-> Menu Ordering & Invariant Enforcement ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfileMenuSlotsInternal(slots: List<ProfileMenuSlotEntity>)

    @Query("DELETE FROM profile_menu_slots WHERE profileId = :profileId")
    suspend fun clearSlotsForProfileInternal(profileId: String)

    @Query("SELECT * FROM profile_menu_slots WHERE profileId = :profileId AND menuId = :menuId LIMIT 1")
    suspend fun getProfileMenuSlot(profileId: String, menuId: String): ProfileMenuSlotEntity?

    /**
     * Saves a profile's left-to-right menu strip while guaranteeing:
     * 1. No duplicate menuId within the same profile.
     * 2. The built-in `all_apps` menu is ALWAYS included once in every profile.
     * 3. Exactly ONE slot is marked `isPrimaryLanding = true` (defaulting to index 0).
     * 4. Dense 0-based `sortOrder` indices.
     */
    @Transaction
    suspend fun saveProfileMenuSlots(
        profileId: String,
        requestedSlots: List<ProfileMenuSlotEntity>
    ) {
        // Ensure all_apps singleton row exists if caller saves before full seed
        if (getMenuById(MenuIds.ALL_APPS) == null) {
            upsertMenu(
                MenuEntity(
                    id = MenuIds.ALL_APPS,
                    title = "all apps",
                    type = MenuType.ALL_APPS,
                    isSystemSingleton = true
                )
            )
        }

        val existingOverrides = getSlotsForProfile(profileId).associateBy { it.menuId }
        val deduplicated = LinkedHashMap<String, ProfileMenuSlotEntity>()
        requestedSlots.forEach { slot ->
            if (!deduplicated.containsKey(slot.menuId)) {
                val preservedOverride = slot.overrideWallpaperId
                    ?: existingOverrides[slot.menuId]?.overrideWallpaperId
                deduplicated[slot.menuId] = slot.copy(
                    profileId = profileId,
                    overrideWallpaperId = preservedOverride
                )
            }
        }

        if (!deduplicated.containsKey(MenuIds.ALL_APPS)) {
            deduplicated[MenuIds.ALL_APPS] = ProfileMenuSlotEntity(
                profileId = profileId,
                menuId = MenuIds.ALL_APPS,
                sortOrder = deduplicated.size,
                isPrimaryLanding = false,
                overrideWallpaperId = existingOverrides[MenuIds.ALL_APPS]?.overrideWallpaperId
            )
        }

        val list = deduplicated.values.toList()
        val chosenPrimaryIndex = list.indexOfFirst { it.isPrimaryLanding }.takeIf { it >= 0 } ?: 0

        val normalized = list.mapIndexed { index, slot ->
            slot.copy(
                profileId = profileId,
                sortOrder = index,
                isPrimaryLanding = index == chosenPrimaryIndex
            )
        }

        clearSlotsForProfileInternal(profileId)
        insertProfileMenuSlotsInternal(normalized)
    }

    @Transaction
    suspend fun setSlotWallpaperOverride(
        profileId: String,
        menuId: String,
        wallpaperId: String?
    ) {
        val current = getSlotsForProfile(profileId)
        val updated = current.map { slot ->
            if (slot.menuId == menuId) slot.copy(overrideWallpaperId = wallpaperId) else slot
        }
        if (updated.isNotEmpty()) {
            clearSlotsForProfileInternal(profileId)
            insertProfileMenuSlotsInternal(updated)
        }
    }

    // --- Shortcut Mutations ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcut(shortcut: MenuShortcutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcuts(shortcuts: List<MenuShortcutEntity>)

    @Update
    suspend fun updateShortcut(shortcut: MenuShortcutEntity)

    @Query("DELETE FROM menu_shortcuts WHERE id = :shortcutId")
    suspend fun deleteShortcut(shortcutId: Long)

    @Transaction
    suspend fun reorderMenuShortcuts(menuId: String, orderedShortcutIds: List<Long>) {
        val current = getShortcutsForMenu(menuId).associateBy { it.id }
        val ordered = mutableListOf<MenuShortcutEntity>()
        orderedShortcutIds.forEach { id ->
            current[id]?.let { ordered.add(it) }
        }
        // Keep any shortcuts not explicitly in orderedShortcutIds at the end
        current.values.forEach { item ->
            if (ordered.none { it.id == item.id }) {
                ordered.add(item)
            }
        }
        ordered.forEachIndexed { index, shortcut ->
            if (shortcut.sortOrder != index) {
                updateShortcut(shortcut.copy(sortOrder = index))
            }
        }
    }

    // --- Trigger Rule Mutations ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTriggerRule(rule: TriggerRuleEntity): Long

    @Query("DELETE FROM trigger_rules WHERE id = :ruleId")
    suspend fun deleteTriggerRule(ruleId: Long)

    @Query("SELECT * FROM trigger_rules WHERE profileId = :profileId ORDER BY id ASC")
    suspend fun getTriggersForProfile(profileId: String): List<TriggerRuleEntity>

    // --- Wallpaper Asset Mutations ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallpaperAsset(asset: WallpaperAssetEntity)

    @Query("DELETE FROM wallpaper_assets WHERE id = :wallpaperId")
    suspend fun deleteWallpaperAsset(wallpaperId: String)
}

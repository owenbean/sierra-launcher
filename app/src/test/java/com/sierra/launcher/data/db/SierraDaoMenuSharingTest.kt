package com.sierra.launcher.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SierraDaoMenuSharingTest {

    private lateinit var db: SierraDatabase
    private lateinit var dao: SierraDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SierraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.sierraDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `shared menu syncs shortcuts across multiple profiles and duplicateMenu forks cleanly`() = runTest {
        dao.upsertProfiles(
            listOf(
                ProfileEntity(ProfileIds.DEFAULT, "Default", ThemePreset.ZUNE_MAGENTA_ORANGE, 999, isBuiltIn = true),
                ProfileEntity(ProfileIds.WORK, "Work", ThemePreset.TEAL_CYAN, 1, isBuiltIn = true)
            )
        )
        val homeMenu = MenuEntity(MenuIds.HOME, "home", MenuType.SHORTCUT_LIST)
        val mediaMenu = MenuEntity(MenuIds.MEDIA, "media", MenuType.SHORTCUT_LIST)
        val calendarMenu = MenuEntity(MenuIds.CALENDAR, "calendar", MenuType.WIDGET_PAGE)
        val allAppsMenu = MenuEntity(MenuIds.ALL_APPS, "all apps", MenuType.ALL_APPS, isSystemSingleton = true)
        dao.upsertMenus(listOf(homeMenu, mediaMenu, calendarMenu, allAppsMenu))

        // Assign media menu to BOTH Default (between home and calendar) and Work (to the left of primary!)
        dao.saveProfileMenuSlots(
            ProfileIds.DEFAULT,
            listOf(
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.HOME, 0, isPrimaryLanding = true),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.MEDIA, 1, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.CALENDAR, 2, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.DEFAULT, MenuIds.ALL_APPS, 3, isPrimaryLanding = false)
            )
        )
        dao.saveProfileMenuSlots(
            ProfileIds.WORK,
            listOf(
                ProfileMenuSlotEntity(ProfileIds.WORK, MenuIds.MEDIA, 0, isPrimaryLanding = false),
                ProfileMenuSlotEntity(ProfileIds.WORK, MenuIds.CALENDAR, 1, isPrimaryLanding = true)
            ) // Note: omitting ALL_APPS here also tests auto-retention of ALL_APPS!
        )

        val workSlots = dao.getSlotsForProfile(ProfileIds.WORK)
        assertEquals(3, workSlots.size)
        assertEquals(listOf(MenuIds.MEDIA, MenuIds.CALENDAR, MenuIds.ALL_APPS), workSlots.map { it.menuId })
        // Calendar at index 1 was marked Primary Landing (allowing Media to sit to the LEFT of Primary!)
        assertEquals(MenuIds.CALENDAR, workSlots.single { it.isPrimaryLanding }.menuId)

        // Add shortcuts to shared media menu -> immediately visible to any profile referencing MenuIds.MEDIA
        val s1 = dao.insertShortcut(MenuShortcutEntity(menuId = MenuIds.MEDIA, customLabel = "podcasts", packageName = "com.podcasts", sortOrder = 0))
        val s2 = dao.insertShortcut(MenuShortcutEntity(menuId = MenuIds.MEDIA, customLabel = "spotify", packageName = "com.spotify.music", sortOrder = 1))

        val sharedShortcuts = dao.getShortcutsForMenu(MenuIds.MEDIA)
        assertEquals(listOf("podcasts", "spotify"), sharedShortcuts.map { it.customLabel })

        // Reorder shortcuts on media
        dao.reorderMenuShortcuts(MenuIds.MEDIA, listOf(s2, s1))
        assertEquals(listOf("spotify", "podcasts"), dao.getShortcutsForMenu(MenuIds.MEDIA).map { it.customLabel })

        // Duplicate media menu -> forks independent copy
        val forked = dao.duplicateMenu(MenuIds.MEDIA, "workout audio")
        assertNotNull(forked)
        val forkedShortcuts = dao.getShortcutsForMenu(forked!!.id)
        assertEquals(listOf("spotify", "podcasts"), forkedShortcuts.map { it.customLabel })

        // Deleting a shortcut on the fork does NOT affect original shared media menu
        dao.deleteShortcut(forkedShortcuts.first().id)
        assertEquals(1, dao.getShortcutsForMenu(forked.id).size)
        assertEquals(2, dao.getShortcutsForMenu(MenuIds.MEDIA).size)
    }

    @Test
    fun `wallpaper foreign keys set null on asset deletion and orphan query detects unreferenced assets`() = runTest {
        val wpUsed = WallpaperAssetEntity(id = "wp_used", kind = WallpaperKind.STILL_IMAGE, localFilePath = "/tmp/a.jpg")
        val wpOrphan = WallpaperAssetEntity(id = "wp_orphan", kind = WallpaperKind.VIDEO_LOOP, localFilePath = "/tmp/b.mp4")
        dao.upsertWallpaperAsset(wpUsed)
        dao.upsertWallpaperAsset(wpOrphan)

        dao.upsertProfile(
            ProfileEntity(
                id = ProfileIds.DEFAULT,
                name = "Default",
                themePreset = ThemePreset.ZUNE_MAGENTA_ORANGE,
                priorityRank = 999,
                isBuiltIn = true,
                baseWallpaperId = wpUsed.id
            )
        )

        val orphans = dao.getUnreferencedWallpaperAssets()
        assertEquals(listOf("wp_orphan"), orphans.map { it.id })

        // Deleting wpUsed sets Profile.baseWallpaperId to null without deleting Profile
        dao.deleteWallpaperAsset(wpUsed.id)
        val reloadedProfile = dao.getProfileById(ProfileIds.DEFAULT)
        assertNotNull(reloadedProfile)
        assertNull(reloadedProfile!!.baseWallpaperId)

        // Built-in Default profile is protected from deleteCustomProfile
        dao.deleteCustomProfile(ProfileIds.DEFAULT)
        assertTrue(dao.getProfileById(ProfileIds.DEFAULT) != null)
    }
}

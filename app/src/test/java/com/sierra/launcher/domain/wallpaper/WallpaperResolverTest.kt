package com.sierra.launcher.domain.wallpaper

import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.db.WallpaperKind
import com.sierra.launcher.data.wallpaper.WallpaperAssetManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperResolverTest {

    private val profileBaseAsset = WallpaperAssetEntity(
        id = "wp_profile",
        kind = WallpaperKind.STILL_IMAGE,
        localFilePath = "/data/wallpapers/profile.jpg",
        scrimAlpha = 0.4f,
        blurRadiusDp = 4f
    )
    private val menuDefaultAsset = WallpaperAssetEntity(
        id = "wp_menu",
        kind = WallpaperKind.VIDEO_LOOP,
        localFilePath = "/data/wallpapers/media_loop.mp4",
        scrimAlpha = 0.55f,
        blurRadiusDp = 8f
    )
    private val slotOverrideAsset = WallpaperAssetEntity(
        id = "wp_slot",
        kind = WallpaperKind.ANIMATED_IMAGE,
        localFilePath = "/data/wallpapers/concert.gif",
        scrimAlpha = 0.5f,
        blurRadiusDp = 2f
    )

    private val assets = listOf(profileBaseAsset, menuDefaultAsset, slotOverrideAsset)
        .associateBy { it.id }

    @Test
    fun `forcePureOledBlack overrides all profile menu and slot wallpapers`() {
        val sleepProfile = ProfileEntity(
            id = "sleep",
            name = "Sleep",
            themePreset = ThemePreset.OLED_BW,
            priorityRank = 0,
            baseWallpaperId = profileBaseAsset.id,
            forcePureOledBlack = true
        )
        val menu = MenuEntity(
            id = "media",
            title = "media",
            type = MenuType.SHORTCUT_LIST,
            defaultWallpaperId = menuDefaultAsset.id
        )
        val slot = ProfileMenuSlotEntity(
            profileId = "sleep",
            menuId = "media",
            sortOrder = 0,
            isPrimaryLanding = true,
            overrideWallpaperId = slotOverrideAsset.id
        )

        val resolved = WallpaperResolver.resolve(sleepProfile, slot, menu, assets)
        assertEquals(ResolvedWallpaper.PureOledBlack, resolved)
    }

    @Test
    fun `three tier cascade prefers slot override then menu default then profile base then theme obsidian`() {
        val profile = ProfileEntity(
            id = "default",
            name = "Default",
            themePreset = ThemePreset.ZUNE_MAGENTA_ORANGE,
            priorityRank = 999,
            baseWallpaperId = profileBaseAsset.id,
            forcePureOledBlack = false
        )
        val menuWithDefault = MenuEntity(
            id = "media",
            title = "media",
            type = MenuType.SHORTCUT_LIST,
            defaultWallpaperId = menuDefaultAsset.id
        )
        val slotWithOverride = ProfileMenuSlotEntity(
            profileId = "default",
            menuId = "media",
            sortOrder = 1,
            overrideWallpaperId = slotOverrideAsset.id
        )

        // 1. Slot override wins
        val r1 = WallpaperResolver.resolve(profile, slotWithOverride, menuWithDefault, assets)
        assertTrue(r1 is ResolvedWallpaper.AnimatedImage)
        assertEquals("wp_slot", (r1 as ResolvedWallpaper.AnimatedImage).assetId)

        // 2. Without slot override, Menu default wins
        val slotNoOverride = slotWithOverride.copy(overrideWallpaperId = null)
        val r2 = WallpaperResolver.resolve(profile, slotNoOverride, menuWithDefault, assets)
        assertTrue(r2 is ResolvedWallpaper.VideoLoop)
        assertEquals("wp_menu", (r2 as ResolvedWallpaper.VideoLoop).assetId)

        // 3. Without menu default, Profile base wins
        val menuNoDefault = menuWithDefault.copy(defaultWallpaperId = null)
        val r3 = WallpaperResolver.resolve(profile, slotNoOverride, menuNoDefault, assets)
        assertTrue(r3 is ResolvedWallpaper.StillImage)
        assertEquals("wp_profile", (r3 as ResolvedWallpaper.StillImage).assetId)

        // 4. Without profile base, ThemeObsidian fallback wins
        val profileNoBase = profile.copy(baseWallpaperId = null)
        val r4 = WallpaperResolver.resolve(profileNoBase, slotNoOverride, menuNoDefault, assets)
        assertEquals(ResolvedWallpaper.ThemeObsidian(ThemePreset.ZUNE_MAGENTA_ORANGE), r4)
    }

    @Test
    fun `classifyMediaKind distinguishes video gif animated webp and still photos`() {
        val gifHeader = "GIF89a...".toByteArray(Charsets.US_ASCII)
        assertEquals(
            WallpaperKind.ANIMATED_IMAGE,
            WallpaperAssetManager.classifyMediaKind("application/octet-stream", "content://media/1", gifHeader, gifHeader.size)
        )

        val animatedWebpHeader = ByteArray(24)
        "RIFF".toByteArray().copyInto(animatedWebpHeader, 0)
        "WEBP".toByteArray().copyInto(animatedWebpHeader, 8)
        "VP8X".toByteArray().copyInto(animatedWebpHeader, 12)
        animatedWebpHeader[20] = 0x02 // animation flag set
        assertEquals(
            WallpaperKind.ANIMATED_IMAGE,
            WallpaperAssetManager.classifyMediaKind("image/webp", "content://media/2", animatedWebpHeader, animatedWebpHeader.size)
        )

        val staticWebpHeader = animatedWebpHeader.copyOf().also { it[20] = 0x00 }
        assertEquals(
            WallpaperKind.STILL_IMAGE,
            WallpaperAssetManager.classifyMediaKind("image/webp", "content://media/3", staticWebpHeader, staticWebpHeader.size)
        )

        assertEquals(
            WallpaperKind.VIDEO_LOOP,
            WallpaperAssetManager.classifyMediaKind("video/mp4", "content://media/4", ByteArray(0), 0)
        )
    }
}

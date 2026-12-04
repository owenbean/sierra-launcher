package com.sierra.launcher.domain.wallpaper

import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.db.WallpaperKind

sealed interface ResolvedWallpaper {
    data object PureOledBlack : ResolvedWallpaper

    data class ThemeObsidian(
        val themePreset: ThemePreset
    ) : ResolvedWallpaper

    data class SolidColor(
        val assetId: String,
        val colorArgb: Long
    ) : ResolvedWallpaper

    data class StillImage(
        val assetId: String,
        val filePath: String,
        val scrimAlpha: Float,
        val blurRadiusDp: Float
    ) : ResolvedWallpaper

    data class AnimatedImage(
        val assetId: String,
        val filePath: String,
        val scrimAlpha: Float,
        val blurRadiusDp: Float
    ) : ResolvedWallpaper

    data class VideoLoop(
        val assetId: String,
        val filePath: String,
        val scrimAlpha: Float,
        val blurRadiusDp: Float
    ) : ResolvedWallpaper

    data class SystemWallpaper(
        val assetId: String,
        val scrimAlpha: Float
    ) : ResolvedWallpaper
}

object WallpaperResolver {

    /**
     * Resolves the effective wallpaper for a given (Profile, Menu) slot according to the 4-tier cascade:
     * 1. Profile.forcePureOledBlack == true -> PureOledBlack (#000000)
     * 2. (Profile x Menu) slot overrideWallpaperId
     * 3. Menu defaultWallpaperId
     * 4. Profile baseWallpaperId (falling back to ThemeObsidian / PureOledBlack for OLED_BW)
     */
    fun resolve(
        profile: ProfileEntity,
        slot: ProfileMenuSlotEntity,
        menu: MenuEntity,
        assetsById: Map<String, WallpaperAssetEntity>
    ): ResolvedWallpaper {
        if (profile.forcePureOledBlack) {
            return ResolvedWallpaper.PureOledBlack
        }

        val chosenAsset = slot.overrideWallpaperId?.let(assetsById::get)
            ?: menu.defaultWallpaperId?.let(assetsById::get)
            ?: profile.baseWallpaperId?.let(assetsById::get)

        if (chosenAsset != null) {
            mapAsset(chosenAsset)?.let { return it }
        }

        return if (profile.themePreset == ThemePreset.OLED_BW) {
            ResolvedWallpaper.PureOledBlack
        } else {
            ResolvedWallpaper.ThemeObsidian(profile.themePreset)
        }
    }

    private fun mapAsset(asset: WallpaperAssetEntity): ResolvedWallpaper? {
        return when (asset.kind) {
            WallpaperKind.SOLID_COLOR -> ResolvedWallpaper.SolidColor(
                assetId = asset.id,
                colorArgb = asset.solidColorArgb
            )

            WallpaperKind.STILL_IMAGE -> asset.localFilePath?.let { path ->
                ResolvedWallpaper.StillImage(
                    assetId = asset.id,
                    filePath = path,
                    scrimAlpha = asset.scrimAlpha.coerceIn(0f, 0.85f),
                    blurRadiusDp = asset.blurRadiusDp.coerceIn(0f, 24f)
                )
            }

            WallpaperKind.ANIMATED_IMAGE -> asset.localFilePath?.let { path ->
                ResolvedWallpaper.AnimatedImage(
                    assetId = asset.id,
                    filePath = path,
                    scrimAlpha = asset.scrimAlpha.coerceIn(0f, 0.85f),
                    blurRadiusDp = asset.blurRadiusDp.coerceIn(0f, 24f)
                )
            }

            WallpaperKind.VIDEO_LOOP -> asset.localFilePath?.let { path ->
                ResolvedWallpaper.VideoLoop(
                    assetId = asset.id,
                    filePath = path,
                    scrimAlpha = asset.scrimAlpha.coerceIn(0f, 0.85f),
                    blurRadiusDp = asset.blurRadiusDp.coerceIn(0f, 24f)
                )
            }

            WallpaperKind.SYSTEM_WALLPAPER -> ResolvedWallpaper.SystemWallpaper(
                assetId = asset.id,
                scrimAlpha = asset.scrimAlpha.coerceIn(0f, 0.85f)
            )
        }
    }
}

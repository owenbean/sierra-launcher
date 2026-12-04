package com.sierra.launcher.data.wallpaper

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.SierraDao
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.db.WallpaperKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class WallpaperAssignScope {
    PROFILE_MENU_SLOT,
    MENU_DEFAULT,
    PROFILE_BASE
}

class WallpaperAssetManager(
    context: Context,
    private val dao: SierraDao
) {
    private val appContext = context.applicationContext
    private val wallpaperDir: File
        get() = File(appContext.filesDir, "wallpapers").apply { mkdirs() }

    suspend fun importMediaWallpaper(
        sourceUri: Uri,
        scrimAlpha: Float = 0.45f,
        blurRadiusDp: Float = 0f
    ): WallpaperAssetEntity? = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val mimeType = resolver.getType(sourceUri)?.lowercase().orEmpty()

        // Peek first 32 bytes to accurately detect GIF or Animated WebP even when MIME is generic
        val headerBytes = ByteArray(32)
        val headerLen = runCatching {
            resolver.openInputStream(sourceUri)?.use { it.read(headerBytes) } ?: 0
        }.getOrDefault(0)

        val kind = classifyMediaKind(mimeType, sourceUri.toString(), headerBytes, headerLen)
        val extension = resolveExtension(mimeType, kind)
        val assetId = "wp_${UUID.randomUUID()}"
        val destFile = File(wallpaperDir, "$assetId.$extension")

        val copied = runCatching {
            resolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
        }.getOrDefault(false)

        if (!copied || !destFile.exists() || destFile.length() == 0L) {
            destFile.delete()
            return@withContext null
        }

        val asset = WallpaperAssetEntity(
            id = assetId,
            kind = kind,
            localFilePath = destFile.absolutePath,
            scrimAlpha = scrimAlpha.coerceIn(0f, 0.85f),
            blurRadiusDp = blurRadiusDp.coerceIn(0f, 24f)
        )
        dao.upsertWallpaperAsset(asset)
        asset
    }

    suspend fun createSystemWallpaperAsset(
        scrimAlpha: Float = 0.35f
    ): WallpaperAssetEntity = withContext(Dispatchers.IO) {
        val asset = WallpaperAssetEntity(
            id = "wp_${UUID.randomUUID()}",
            kind = WallpaperKind.SYSTEM_WALLPAPER,
            scrimAlpha = scrimAlpha.coerceIn(0f, 0.85f),
            blurRadiusDp = 0f
        )
        dao.upsertWallpaperAsset(asset)
        asset
    }

    suspend fun createSolidColorAsset(
        colorArgb: Long
    ): WallpaperAssetEntity = withContext(Dispatchers.IO) {
        val asset = WallpaperAssetEntity(
            id = "wp_${UUID.randomUUID()}",
            kind = WallpaperKind.SOLID_COLOR,
            solidColorArgb = colorArgb,
            scrimAlpha = 0f,
            blurRadiusDp = 0f
        )
        dao.upsertWallpaperAsset(asset)
        asset
    }

    suspend fun updateEffects(
        wallpaperId: String,
        scrimAlpha: Float,
        blurRadiusDp: Float
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getWallpaperAssetById(wallpaperId) ?: return@withContext
        dao.upsertWallpaperAsset(
            existing.copy(
                scrimAlpha = scrimAlpha.coerceIn(0f, 0.85f),
                blurRadiusDp = blurRadiusDp.coerceIn(0f, 24f)
            )
        )
    }

    suspend fun assignWallpaper(
        scope: WallpaperAssignScope,
        profileId: String,
        menuId: String?,
        wallpaperId: String?
    ) = withContext(Dispatchers.IO) {
        when (scope) {
            WallpaperAssignScope.PROFILE_MENU_SLOT -> {
                if (menuId != null) {
                    dao.setSlotWallpaperOverride(profileId, menuId, wallpaperId)
                }
            }

            WallpaperAssignScope.MENU_DEFAULT -> {
                if (menuId != null && menuId != MenuIds.ALL_APPS) {
                    val menu = dao.getMenuById(menuId)
                    if (menu != null) {
                        dao.upsertMenu(menu.copy(defaultWallpaperId = wallpaperId))
                    }
                } else if (menuId == MenuIds.ALL_APPS) {
                    val menu = dao.getMenuById(MenuIds.ALL_APPS)
                    if (menu != null) {
                        dao.upsertMenu(menu.copy(defaultWallpaperId = wallpaperId))
                    }
                }
            }

            WallpaperAssignScope.PROFILE_BASE -> {
                val profile = dao.getProfileById(profileId)
                if (profile != null) {
                    dao.upsertProfile(profile.copy(baseWallpaperId = wallpaperId))
                }
            }
        }
        pruneOrphanedWallpapers()
    }

    suspend fun pruneOrphanedWallpapers() = withContext(Dispatchers.IO) {
        val orphans = dao.getUnreferencedWallpaperAssets()
        for (orphan in orphans) {
            orphan.localFilePath?.let { path ->
                runCatching { File(path).delete() }
            }
            dao.deleteWallpaperAsset(orphan.id)
        }
    }

    companion object {
        internal fun classifyMediaKind(
            mimeType: String,
            uriString: String,
            header: ByteArray,
            headerLen: Int
        ): WallpaperKind {
            val lowerUri = uriString.lowercase()
            if (mimeType.startsWith("video/") ||
                lowerUri.endsWith(".mp4") ||
                lowerUri.endsWith(".webm") ||
                lowerUri.endsWith(".mkv")
            ) {
                return WallpaperKind.VIDEO_LOOP
            }

            if (mimeType == "image/gif" || lowerUri.endsWith(".gif") || isGifHeader(header, headerLen)) {
                return WallpaperKind.ANIMATED_IMAGE
            }

            if (isAnimatedWebpHeader(header, headerLen)) {
                return WallpaperKind.ANIMATED_IMAGE
            }

            return WallpaperKind.STILL_IMAGE
        }

        private fun isGifHeader(header: ByteArray, len: Int): Boolean {
            if (len < 6) return false
            val prefix = String(header, 0, 6, Charsets.US_ASCII)
            return prefix == "GIF87a" || prefix == "GIF89a"
        }

        private fun isAnimatedWebpHeader(header: ByteArray, len: Int): Boolean {
            if (len < 21) return false
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val webp = String(header, 8, 4, Charsets.US_ASCII)
            val vp8x = String(header, 12, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || webp != "WEBP") return false
            // In WebP VP8X extended format, byte 20 bit 1 (0x02) signals Animation
            return vp8x == "VP8X" && (header[20].toInt() and 0x02) != 0
        }

        private fun resolveExtension(mimeType: String, kind: WallpaperKind): String {
            val mapped = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            if (!mapped.isNullOrBlank()) return mapped
            return when (kind) {
                WallpaperKind.VIDEO_LOOP -> "mp4"
                WallpaperKind.ANIMATED_IMAGE -> "gif"
                else -> "jpg"
            }
        }
    }
}

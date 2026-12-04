package com.sierra.launcher.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object ProfileIds {
    const val SLEEP = "sleep"
    const val WORK = "work"
    const val DEFAULT = "default"
    const val DEFAULT_PRIORITY_RANK = 999
}

object MenuIds {
    const val HOME = "home"
    const val MEDIA = "media"
    const val WORK = "work_menu"
    const val SLEEP = "sleep_menu"
    const val CALENDAR = "calendar"
    const val ALL_APPS = "all_apps"
}

enum class ThemePreset(val displayName: String) {
    ZUNE_MAGENTA_ORANGE("Zune Magenta & Orange"),
    TEAL_CYAN("Teal & Cyan"),
    OLED_BW("Pure OLED Black & White"),
    AMBER_GOLD("Amber & Gold"),
    COBALT_VIOLET("Cobalt & Violet"),
    CRIMSON_CORAL("Crimson & Coral"),
    EMERALD_LIME("Emerald & Lime")
}

enum class MenuType(val displayName: String) {
    SHORTCUT_LIST("Shortcut List"),
    WIDGET_PAGE("Widget Page"),
    ALL_APPS("All Apps Drawer")
}

enum class WallpaperKind(val displayName: String) {
    SOLID_COLOR("Solid Color"),
    STILL_IMAGE("Picture"),
    ANIMATED_IMAGE("Animated GIF / WebP"),
    VIDEO_LOOP("Animated Video (MP4 / WebM)"),
    SYSTEM_WALLPAPER("Android System Wallpaper")
}

enum class TriggerType(val displayName: String) {
    WIFI_SSID("Wi-Fi Network (SSID)"),
    TIME_SCHEDULE("Time & Day Schedule"),
    BLUETOOTH_DEVICE("Bluetooth Device"),
    CHARGING_STATE("Charging State")
}

enum class TriggerCombineMode(val displayName: String) {
    ANY("Any trigger matches (OR)"),
    ALL("All triggers must match (AND)")
}

enum class ChargingMode(val displayName: String) {
    ANY_CHARGING("Charging (Wired or Wireless)"),
    AC_USB("Wired Charging (AC / USB)"),
    WIRELESS("Wireless Charging"),
    UNPLUGGED("Unplugged / Discharging")
}

@Entity(tableName = "wallpaper_assets")
data class WallpaperAssetEntity(
    @PrimaryKey val id: String,
    val kind: WallpaperKind,
    val localFilePath: String? = null,
    val solidColorArgb: Long = 0xFF0D0D11,
    val scrimAlpha: Float = 0.45f,
    val blurRadiusDp: Float = 0f
)

@Entity(
    tableName = "profiles",
    foreignKeys = [
        ForeignKey(
            entity = WallpaperAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["baseWallpaperId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("baseWallpaperId"), Index("priorityRank")]
)
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val themePreset: ThemePreset,
    val priorityRank: Int,
    val isBuiltIn: Boolean = false,
    val isEnabled: Boolean = true,
    val combineMode: TriggerCombineMode = TriggerCombineMode.ANY,
    val baseWallpaperId: String? = null,
    val forcePureOledBlack: Boolean = false
)

@Entity(
    tableName = "menus",
    foreignKeys = [
        ForeignKey(
            entity = WallpaperAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["defaultWallpaperId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("defaultWallpaperId")]
)
data class MenuEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: MenuType,
    val appWidgetId: Int? = null,
    val widgetProvider: String? = null,
    val defaultWallpaperId: String? = null,
    val isSystemSingleton: Boolean = false
)

@Entity(
    tableName = "profile_menu_slots",
    primaryKeys = ["profileId", "menuId"],
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MenuEntity::class,
            parentColumns = ["id"],
            childColumns = ["menuId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WallpaperAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["overrideWallpaperId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("profileId"),
        Index("menuId"),
        Index("overrideWallpaperId")
    ]
)
data class ProfileMenuSlotEntity(
    val profileId: String,
    val menuId: String,
    val sortOrder: Int,
    val isPrimaryLanding: Boolean = false,
    val overrideWallpaperId: String? = null
)

@Entity(
    tableName = "menu_shortcuts",
    foreignKeys = [
        ForeignKey(
            entity = MenuEntity::class,
            parentColumns = ["id"],
            childColumns = ["menuId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("menuId")]
)
data class MenuShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val menuId: String,
    val customLabel: String,
    val packageName: String,
    val activityName: String? = null,
    val userSerialNumber: Long = 0L,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "trigger_rules",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId")]
)
data class TriggerRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: String,
    val type: TriggerType,
    val isEnabled: Boolean = true,
    val wifiSsid: String? = null,
    val startMinuteOfDay: Int? = null,
    val endMinuteOfDay: Int? = null,
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    val btDeviceAddress: String? = null,
    val btDeviceName: String? = null,
    val chargingMode: ChargingMode? = null
) {
    companion object {
        const val ALL_DAYS_MASK = 0b1111111
        const val WEEKDAYS_MASK = 0b0011111
        const val WEEKENDS_MASK = 0b1100000
    }
}

package com.sierra.launcher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class SierraTypeConverters {
    @TypeConverter
    fun fromThemePreset(value: ThemePreset): String = value.name

    @TypeConverter
    fun toThemePreset(value: String): ThemePreset =
        runCatching { ThemePreset.valueOf(value) }.getOrDefault(ThemePreset.ZUNE_MAGENTA_ORANGE)

    @TypeConverter
    fun fromMenuType(value: MenuType): String = value.name

    @TypeConverter
    fun toMenuType(value: String): MenuType =
        runCatching { MenuType.valueOf(value) }.getOrDefault(MenuType.SHORTCUT_LIST)

    @TypeConverter
    fun fromWallpaperKind(value: WallpaperKind): String = value.name

    @TypeConverter
    fun toWallpaperKind(value: String): WallpaperKind =
        runCatching { WallpaperKind.valueOf(value) }.getOrDefault(WallpaperKind.SOLID_COLOR)

    @TypeConverter
    fun fromTriggerType(value: TriggerType): String = value.name

    @TypeConverter
    fun toTriggerType(value: String): TriggerType =
        runCatching { TriggerType.valueOf(value) }.getOrDefault(TriggerType.WIFI_SSID)

    @TypeConverter
    fun fromCombineMode(value: TriggerCombineMode): String = value.name

    @TypeConverter
    fun toCombineMode(value: String): TriggerCombineMode =
        runCatching { TriggerCombineMode.valueOf(value) }.getOrDefault(TriggerCombineMode.ANY)

    @TypeConverter
    fun fromChargingMode(value: ChargingMode?): String? = value?.name

    @TypeConverter
    fun toChargingMode(value: String?): ChargingMode? =
        value?.let { runCatching { ChargingMode.valueOf(it) }.getOrNull() }
}

@Database(
    entities = [
        WallpaperAssetEntity::class,
        ProfileEntity::class,
        MenuEntity::class,
        ProfileMenuSlotEntity::class,
        MenuShortcutEntity::class,
        TriggerRuleEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(SierraTypeConverters::class)
abstract class SierraDatabase : RoomDatabase() {
    abstract fun sierraDao(): SierraDao

    companion object {
        fun build(context: Context): SierraDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SierraDatabase::class.java,
                "sierra_launcher.db"
            )
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}

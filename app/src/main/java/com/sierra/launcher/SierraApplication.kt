package com.sierra.launcher

import android.app.Application
import android.content.Context
import com.sierra.launcher.data.apps.InstalledAppsRepository
import com.sierra.launcher.data.db.SierraDao
import com.sierra.launcher.data.db.SierraDatabase
import com.sierra.launcher.data.prefs.LauncherPreferences
import com.sierra.launcher.data.seed.DatabaseSeeder
import com.sierra.launcher.data.wallpaper.WallpaperAssetManager
import com.sierra.launcher.data.weather.WeatherRepository
import com.sierra.launcher.domain.context.ContextSignalMonitor
import com.sierra.launcher.domain.engine.ActiveLauncherStateUseCase
import com.sierra.launcher.ui.widget.SierraAppWidgetHost

class SierraContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SierraDatabase = SierraDatabase.build(appContext)
    val dao: SierraDao = database.sierraDao()
    val preferences: LauncherPreferences = LauncherPreferences(appContext)
    val appsRepository: InstalledAppsRepository = InstalledAppsRepository(appContext)
    val wallpaperManager: WallpaperAssetManager = WallpaperAssetManager(appContext, dao)
    val weatherRepository: WeatherRepository = WeatherRepository(appContext, preferences)
    val contextMonitor: ContextSignalMonitor = ContextSignalMonitor(appContext)
    val widgetHost: SierraAppWidgetHost = SierraAppWidgetHost(appContext)

    val databaseSeeder: DatabaseSeeder = DatabaseSeeder(
        context = appContext,
        dao = dao,
        preferences = preferences,
        appsRepository = appsRepository
    )

    val activeLauncherStateUseCase: ActiveLauncherStateUseCase = ActiveLauncherStateUseCase(
        dao = dao,
        preferences = preferences,
        contextMonitor = contextMonitor
    )
}

class SierraApplication : Application() {
    lateinit var container: SierraContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = SierraContainer(this)
    }
}

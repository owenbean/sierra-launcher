package com.sierra.launcher

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.wallpaper.WallpaperAssignScope
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.ui.LauncherViewModel
import com.sierra.launcher.ui.home.CircularZunePager
import com.sierra.launcher.ui.settings.SettingsStudioOverlay
import com.sierra.launcher.ui.sheets.AllAppsItemActionSheet
import com.sierra.launcher.ui.sheets.AppPickerDialog
import com.sierra.launcher.ui.sheets.MenuQuickEditSheet
import com.sierra.launcher.ui.sheets.ProfileSwitcherSheet
import com.sierra.launcher.ui.sheets.ShortcutActionSheet
import com.sierra.launcher.ui.sheets.WeatherSheet
import com.sierra.launcher.ui.sheets.WidgetPickerDialog
import com.sierra.launcher.ui.theme.SierraZuneTheme
import com.sierra.launcher.ui.widget.CandidateWidgetProvider

private data class PendingWallpaperPickRequest(
    val scope: WallpaperAssignScope,
    val profileId: String,
    val menuId: String?
)

private data class PendingWidgetBindRequest(
    val menuId: String,
    val appWidgetId: Int,
    val providerInfo: AppWidgetProviderInfo
)

class MainActivity : ComponentActivity() {

    private val container: SierraContainer
        get() = (application as SierraApplication).container

    private val viewModel: LauncherViewModel by viewModels {
        LauncherViewModel.factory(container)
    }

    private var homePressNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setContent {
            SierraLauncherRoot(
                container = container,
                viewModel = viewModel,
                homePressNonce = homePressNonce,
                onUpdateSystemWallpaperFlag = ::updateSystemWallpaperWindowFlag,
                onLaunchWidgetConfigureActivity = ::launchWidgetConfigurationIfNeeded,
                onRequestDefaultHomeRole = ::requestDefaultHomeRole
            )
        }
    }

    override fun onStart() {
        super.onStart()
        container.contextMonitor.startMonitoring()
        runCatching { container.widgetHost.startListening() }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onLauncherResumed()
    }

    override fun onStop() {
        runCatching { container.widgetHost.stopListening() }
        container.contextMonitor.stopMonitoring()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Pressing system Home returns to the active profile's Primary Landing Menu & closes overlays
        homePressNonce++
    }

    private fun updateSystemWallpaperWindowFlag(showSystemWallpaper: Boolean) {
        if (showSystemWallpaper) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        }
    }

    private fun launchWidgetConfigurationIfNeeded(
        appWidgetId: Int,
        providerInfo: AppWidgetProviderInfo,
        onConfigured: () -> Unit
    ) {
        if (providerInfo.configure != null) {
            val started = runCatching {
                container.widgetHost.startAppWidgetConfigureActivityForResult(
                    this,
                    appWidgetId,
                    0,
                    REQUEST_CODE_CONFIGURE_WIDGET,
                    null
                )
                true
            }.getOrDefault(false)
            if (started) {
                pendingConfigureCallback = onConfigured
                return
            }
        }
        onConfigured()
    }

    private var pendingConfigureCallback: (() -> Unit)? = null

    @Deprecated("Required by AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_CONFIGURE_WIDGET) {
            val cb = pendingConfigureCallback
            pendingConfigureCallback = null
            if (resultCode == Activity.RESULT_OK) {
                cb?.invoke()
            }
        }
    }

    private fun requestDefaultHomeRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
            if (roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                Toast.makeText(this, "Sierra Launcher is already your default Home app", Toast.LENGTH_SHORT).show()
                return
            }
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            defaultHomeRoleLauncher.launch(intent)
        } else {
            runCatching {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }
    }

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* User selected default launcher */ }

    companion object {
        private const val REQUEST_CODE_CONFIGURE_WIDGET = 4102
    }
}

@Composable
private fun SierraLauncherRoot(
    container: SierraContainer,
    viewModel: LauncherViewModel,
    homePressNonce: Int,
    onUpdateSystemWallpaperFlag: (Boolean) -> Unit,
    onLaunchWidgetConfigureActivity: (Int, AppWidgetProviderInfo, () -> Unit) -> Unit,
    onRequestDefaultHomeRole: () -> Unit
) {
    val domainState by viewModel.domainState.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val weatherStatus by viewModel.weatherStatusMessage.collectAsStateWithLifecycle()
    val bondedBtDevices by viewModel.bondedBluetoothDevices.collectAsStateWithLifecycle()

    // Modal Sheet & Studio Overlay states (reset cleanly whenever homePressNonce increments!)
    var showProfileSwitcher by remember(homePressNonce) { mutableStateOf(false) }
    var showWeatherSheet by remember(homePressNonce) { mutableStateOf(false) }
    var editingShortcutContext by remember(homePressNonce) {
        mutableStateOf<Pair<ResolvedMenuSlot, MenuShortcutEntity>?>(null)
    }
    var quickEditingMenuSlot by remember(homePressNonce) { mutableStateOf<ResolvedMenuSlot?>(null) }
    var addingShortcutToMenu by remember(homePressNonce) { mutableStateOf<MenuEntity?>(null) }
    var longPressedAllAppsItem by remember(homePressNonce) { mutableStateOf<InstalledApp?>(null) }
    var widgetPickerTargetMenu by remember(homePressNonce) { mutableStateOf<MenuEntity?>(null) }
    var showSettingsOverlay by remember(homePressNonce) { mutableStateOf(false) }
    var initialSettingsProfileId by remember(homePressNonce) { mutableStateOf<String?>(null) }

    var pendingWallpaperPick by remember { mutableStateOf<PendingWallpaperPickRequest?>(null) }
    var pendingWidgetBind by remember { mutableStateOf<PendingWidgetBindRequest?>(null) }

    // Activity Result Launchers for Photo Picker, JIT Permissions, and AppWidget Binding
    val visualMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val req = pendingWallpaperPick
        pendingWallpaperPick = null
        if (uri != null && req != null) {
            viewModel.importAndAssignMediaWallpaper(
                uri = uri,
                scope = req.scope,
                profileId = req.profileId,
                menuId = req.menuId
            )
        }
    }

    val fineLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        container.contextMonitor.refreshNow()
    }

    val bluetoothConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        container.contextMonitor.refreshNow()
        viewModel.refreshBondedBluetoothDevices()
    }

    val coarseWeatherLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.activateAutoCoarseWeatherLocation()
        }
    }

    val widgetBindLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingWidgetBind
        pendingWidgetBind = null
        if (pending != null) {
            if (result.resultCode == Activity.RESULT_OK) {
                onLaunchWidgetConfigureActivity(
                    pending.appWidgetId,
                    pending.providerInfo
                ) {
                    viewModel.saveBoundWidgetForMenu(
                        menuId = pending.menuId,
                        appWidgetId = pending.appWidgetId,
                        providerComponent = pending.providerInfo.provider.flattenToString()
                    )
                }
            } else {
                runCatching { container.widgetHost.deleteAppWidgetId(pending.appWidgetId) }
            }
        }
    }

    fun initiateWidgetBind(menu: MenuEntity, candidate: CandidateWidgetProvider) {
        val widgetId = container.widgetHost.allocateAppWidgetId()
        val providerComponent = candidate.info.provider
        val allowedDirectly = runCatching {
            container.widgetHost.appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, providerComponent)
        }.getOrDefault(false)

        if (allowedDirectly) {
            onLaunchWidgetConfigureActivity(widgetId, candidate.info) {
                viewModel.saveBoundWidgetForMenu(
                    menuId = menu.id,
                    appWidgetId = widgetId,
                    providerComponent = providerComponent.flattenToString()
                )
            }
        } else {
            pendingWidgetBind = PendingWidgetBindRequest(
                menuId = menu.id,
                appWidgetId = widgetId,
                providerInfo = candidate.info
            )
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, providerComponent)
            }
            widgetBindLauncher.launch(bindIntent)
        }
    }

    fun requestMediaWallpaperPicker(
        scope: WallpaperAssignScope,
        profileId: String,
        menuId: String?
    ) {
        pendingWallpaperPick = PendingWallpaperPickRequest(scope, profileId, menuId)
        visualMediaPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    val activePreset = domainState.activeProfile?.themePreset ?: ThemePreset.ZUNE_MAGENTA_ORANGE
    val forceOled = domainState.activeProfile?.forcePureOledBlack ?: false
    val forceLowercase = domainState.prefs.forceLowercaseLabels

    SierraZuneTheme(
        preset = activePreset,
        forcePureOledBlack = forceOled,
        forceLowercase = forceLowercase
    ) {
        if (!domainState.isReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color.Black)
            )
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                CircularZunePager(
                    domainState = domainState,
                    installedApps = installedApps,
                    widgetHost = container.widgetHost,
                    homeResetNonce = homePressNonce,
                    onSystemWallpaperRequiredChange = onUpdateSystemWallpaperFlag,
                    onTapClock = viewModel::openClockOrAlarms,
                    onTapWeather = {
                        if (!viewModel.launchConfiguredWeatherApp()) {
                            showWeatherSheet = true
                        }
                    },
                    onOpenProfileSwitcher = { showProfileSwitcher = true },
                    onLaunchShortcut = viewModel::launchShortcut,
                    onLongPressShortcut = { slot, sc ->
                        editingShortcutContext = slot to sc
                    },
                    onLaunchApp = viewModel::launchApp,
                    onLongPressApp = { app -> longPressedAllAppsItem = app },
                    onRequestBindWidget = { menu, candidate ->
                        if (candidate != null) {
                            initiateWidgetBind(menu, candidate)
                        } else {
                            widgetPickerTargetMenu = menu
                        }
                    },
                    onOpenWidgetPicker = { menu -> widgetPickerTargetMenu = menu },
                    onOpenMenuQuickEdit = { slot -> quickEditingMenuSlot = slot },
                    onOpenSettings = {
                        initialSettingsProfileId = null
                        showSettingsOverlay = true
                    }
                )

                if (showSettingsOverlay) {
                    SettingsStudioOverlay(
                        domainState = domainState,
                        installedApps = installedApps,
                        bondedBluetoothDevices = bondedBtDevices,
                        initialProfileIdToEdit = initialSettingsProfileId,
                        onCloseSettings = {
                            showSettingsOverlay = false
                            initialSettingsProfileId = null
                        },
                        onCreateProfile = { name, preset ->
                            viewModel.createProfile(name, preset)
                        },
                        onUpdateProfile = viewModel::updateProfile,
                        onDeleteProfile = viewModel::deleteProfile,
                        onMoveProfilePriority = viewModel::moveProfilePriority,
                        onSaveProfileMenuSlots = viewModel::saveProfileMenuSlots,
                        onCreateMenu = viewModel::createMenu,
                        onUpdateMenu = viewModel::updateMenu,
                        onDuplicateMenu = viewModel::duplicateMenu,
                        onDeleteMenu = viewModel::deleteMenu,
                        onOpenWidgetPickerForMenu = { menu -> widgetPickerTargetMenu = menu },
                        onAddShortcutToMenu = viewModel::addShortcutToMenu,
                        onUpdateShortcut = viewModel::updateShortcut,
                        onMoveShortcut = viewModel::moveShortcut,
                        onDeleteShortcut = viewModel::deleteShortcut,
                        onSaveTriggerRule = viewModel::saveTriggerRule,
                        onDeleteTriggerRule = viewModel::deleteTriggerRule,
                        onRequestFineLocationPermission = {
                            fineLocationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        },
                        onRequestBluetoothPermission = {
                            bluetoothConnectPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        },
                        onPickMediaWallpaper = ::requestMediaWallpaperPicker,
                        onSetSystemWallpaper = viewModel::assignSystemWallpaper,
                        onClearWallpaperAtScope = viewModel::clearWallpaperAtScope,
                        onUpdateWallpaperEffects = viewModel::updateWallpaperEffects,
                        onToggleShowProfileBadge = viewModel::setShowActiveProfileBadge,
                        onToggleWrapAroundPivots = viewModel::setWrapAroundPivots,
                        onToggleForceLowercase = viewModel::setForceLowercaseLabels,
                        onToggleShowWeatherOnHome = viewModel::setShowWeatherOnHome,
                        onToggleShowWeatherInSleep = viewModel::setShowWeatherInSleepMode,
                        onOpenWeatherSheet = { showWeatherSheet = true },
                        onRequestDefaultHomeRole = onRequestDefaultHomeRole
                    )
                }
            }

            // --- Modal Bottom Sheets & Dialogs ---

            if (showProfileSwitcher) {
                ProfileSwitcherSheet(
                    profiles = domainState.allProfiles,
                    activeProfile = domainState.activeProfile,
                    autoProfile = domainState.autoProfile,
                    isManualOverrideActive = domainState.isManualOverrideActive,
                    triggersByProfileId = domainState.triggersByProfileId,
                    onSelectManualOverride = viewModel::selectManualOverride,
                    onClearManualOverride = viewModel::clearManualOverride,
                    onOpenProfileSettings = {
                        initialSettingsProfileId = null
                        showSettingsOverlay = true
                    },
                    onDismiss = { showProfileSwitcher = false }
                )
            }

            if (showWeatherSheet) {
                WeatherSheet(
                    weather = domainState.weather,
                    prefs = domainState.prefs,
                    installedApps = installedApps,
                    statusMessage = weatherStatus,
                    onSearchCities = viewModel::searchWeatherCities,
                    onSelectCity = viewModel::selectManualWeatherCity,
                    onSelectUseCurrentLocation = {
                        if (container.weatherRepository.hasCoarseLocationPermission()) {
                            viewModel.activateAutoCoarseWeatherLocation()
                        } else {
                            coarseWeatherLocationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    },
                    onSelectTemperatureUnit = viewModel::setTemperatureUnitPref,
                    onSelectTargetWeatherApp = viewModel::setWeatherTargetApp,
                    onRefreshNow = viewModel::refreshWeatherNow,
                    onDismiss = { showWeatherSheet = false }
                )
            }

            if (editingShortcutContext != null) {
                val (slot, shortcut) = editingShortcutContext!!
                val sharedCount = domainState.slotsByProfileId.values.count { list ->
                    list.any { it.menuId == slot.menu.id }
                }
                val liveShortcuts = domainState.shortcutsByMenuId[slot.menu.id].orEmpty()
                ShortcutActionSheet(
                    menu = slot.menu,
                    shortcut = shortcut,
                    menuShortcuts = liveShortcuts,
                    sharedProfileCount = sharedCount,
                    installedApps = installedApps,
                    onSaveShortcut = viewModel::updateShortcut,
                    onMoveShortcut = viewModel::moveShortcut,
                    onDeleteShortcut = viewModel::deleteShortcut,
                    onAddAnotherShortcut = { addingShortcutToMenu = slot.menu },
                    onDismiss = { editingShortcutContext = null }
                )
            }

            if (quickEditingMenuSlot != null && domainState.activeProfile != null) {
                val targetSlot = quickEditingMenuSlot!!
                // Read live slot from domainState so wallpaper slider adjustments reflect instantaneously
                val liveSlot = domainState.activeMenus.firstOrNull {
                    it.menu.id == targetSlot.menu.id
                } ?: targetSlot

                MenuQuickEditSheet(
                    activeProfile = domainState.activeProfile!!,
                    resolvedSlot = liveSlot,
                    wallpapersById = domainState.wallpapersById,
                    onOpenProfileSwitcher = { showProfileSwitcher = true },
                    onAddShortcutToMenu = { menu -> addingShortcutToMenu = menu },
                    onDuplicateMenu = viewModel::duplicateMenu,
                    onOpenWidgetPicker = { menu -> widgetPickerTargetMenu = menu },
                    onPickMediaWallpaper = ::requestMediaWallpaperPicker,
                    onSetSystemWallpaper = viewModel::assignSystemWallpaper,
                    onClearWallpaperAtScope = viewModel::clearWallpaperAtScope,
                    onUpdateWallpaperEffects = viewModel::updateWallpaperEffects,
                    onOpenProfileMenuEditor = { profile ->
                        initialSettingsProfileId = profile.id
                        showSettingsOverlay = true
                    },
                    onOpenSettings = {
                        initialSettingsProfileId = null
                        showSettingsOverlay = true
                    },
                    onDismiss = { quickEditingMenuSlot = null }
                )
            }

            if (addingShortcutToMenu != null) {
                val menu = addingShortcutToMenu!!
                AppPickerDialog(
                    title = "add shortcut to ${menu.title}",
                    installedApps = installedApps,
                    onSelectApp = { app ->
                        if (app != null) viewModel.addShortcutToMenu(menu, app)
                    },
                    onDismiss = { addingShortcutToMenu = null }
                )
            }

            if (longPressedAllAppsItem != null) {
                AllAppsItemActionSheet(
                    app = longPressedAllAppsItem!!,
                    availableMenus = domainState.allMenus,
                    onAddAppToMenu = { menu, app -> viewModel.addShortcutToMenu(menu, app) },
                    onOpenAppInfo = viewModel::openAppInfo,
                    onDismiss = { longPressedAllAppsItem = null }
                )
            }

            if (widgetPickerTargetMenu != null) {
                val targetMenu = widgetPickerTargetMenu!!
                val prioritizeCal = targetMenu.id == MenuIds.CALENDAR ||
                    targetMenu.title.equals("calendar", ignoreCase = true)
                val providers = remember(targetMenu.id, prioritizeCal) {
                    container.widgetHost.getAvailableProviders(prioritizeCalendar = prioritizeCal)
                }
                WidgetPickerDialog(
                    menu = targetMenu,
                    providers = providers,
                    onSelectProvider = { candidate ->
                        initiateWidgetBind(targetMenu, candidate)
                    },
                    onDismiss = { widgetPickerTargetMenu = null }
                )
            }
        }
    }
}

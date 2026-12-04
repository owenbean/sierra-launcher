package com.sierra.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileIds
import com.sierra.launcher.data.db.ProfileMenuSlotEntity
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.TriggerCombineMode
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.db.WallpaperKind
import com.sierra.launcher.data.wallpaper.WallpaperAssignScope
import com.sierra.launcher.domain.context.BtDeviceIdentifier
import com.sierra.launcher.domain.engine.LauncherDomainState
import com.sierra.launcher.domain.engine.TriggerEvaluator
import com.sierra.launcher.ui.sheets.AppPickerDialog
import com.sierra.launcher.ui.sheets.ShortcutActionSheet
import com.sierra.launcher.ui.theme.ZunePalettes
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import kotlin.math.roundToInt

enum class SettingsTab(val title: String) {
    PROFILES("profiles"),
    MENUS("menus"),
    DISPLAY_WEATHER("display & weather")
}

@Composable
fun SettingsStudioOverlay(
    domainState: LauncherDomainState,
    installedApps: List<InstalledApp>,
    bondedBluetoothDevices: List<BtDeviceIdentifier>,
    initialProfileIdToEdit: String?,
    onCloseSettings: () -> Unit,
    onCreateProfile: (String, ThemePreset) -> Unit,
    onUpdateProfile: (ProfileEntity) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onMoveProfilePriority: (ProfileEntity, Int) -> Unit,
    onSaveProfileMenuSlots: (String, List<ProfileMenuSlotEntity>) -> Unit,
    onCreateMenu: (String, MenuType, attachToProfileId: String?) -> Unit,
    onUpdateMenu: (MenuEntity) -> Unit,
    onDuplicateMenu: (MenuEntity) -> Unit,
    onDeleteMenu: (String) -> Unit,
    onOpenWidgetPickerForMenu: (MenuEntity) -> Unit,
    onAddShortcutToMenu: (MenuEntity, InstalledApp) -> Unit,
    onUpdateShortcut: (MenuShortcutEntity) -> Unit,
    onMoveShortcut: (MenuShortcutEntity, Int) -> Unit,
    onDeleteShortcut: (MenuShortcutEntity) -> Unit,
    onSaveTriggerRule: (TriggerRuleEntity) -> Unit,
    onDeleteTriggerRule: (Long) -> Unit,
    onRequestFineLocationPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onPickMediaWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onSetSystemWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onClearWallpaperAtScope: (WallpaperAssignScope, String, String?) -> Unit,
    onUpdateWallpaperEffects: (String, Float, Float) -> Unit,
    onToggleShowProfileBadge: (Boolean) -> Unit,
    onToggleWrapAroundPivots: (Boolean) -> Unit,
    onToggleForceLowercase: (Boolean) -> Unit,
    onToggleShowWeatherOnHome: (Boolean) -> Unit,
    onToggleShowWeatherInSleep: (Boolean) -> Unit,
    onOpenWeatherSheet: () -> Unit,
    onRequestDefaultHomeRole: () -> Unit
) {
    val palette = ZuneTheme.palette

    var activeTab by remember { mutableStateOf(SettingsTab.PROFILES) }
    var editingProfileId by remember(initialProfileIdToEdit) {
        mutableStateOf(initialProfileIdToEdit)
    }
    var editingMenuId by remember { mutableStateOf<String?>(null) }

    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var showCreateMenuDialogForProfile by remember { mutableStateOf<String?>(null) }
    var showCreateStandaloneMenuDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        when {
            editingMenuId != null -> editingMenuId = null
            editingProfileId != null -> editingProfileId = null
            else -> onCloseSettings()
        }
    }

    val editingProfile = editingProfileId?.let { id ->
        domainState.allProfiles.firstOrNull { it.id == id }
    }
    val editingMenu = editingMenuId?.let { id ->
        domainState.allMenus.firstOrNull { it.id == id }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        when {
            editingMenu != null -> {
                MenuDetailEditorScreen(
                    menu = editingMenu,
                    shortcuts = domainState.shortcutsByMenuId[editingMenu.id].orEmpty(),
                    assignedProfiles = domainState.allProfiles.filter { p ->
                        domainState.slotsByProfileId[p.id].orEmpty().any { it.menuId == editingMenu.id }
                    },
                    wallpapersById = domainState.wallpapersById,
                    activeProfileIdForWallpaperContext = editingProfile?.id
                        ?: domainState.activeProfile?.id
                        ?: ProfileIds.DEFAULT,
                    installedApps = installedApps,
                    onBack = { editingMenuId = null },
                    onUpdateMenu = onUpdateMenu,
                    onDuplicateMenu = onDuplicateMenu,
                    onDeleteMenu = {
                        onDeleteMenu(editingMenu.id)
                        editingMenuId = null
                    },
                    onOpenWidgetPicker = { onOpenWidgetPickerForMenu(editingMenu) },
                    onAddShortcut = { app -> onAddShortcutToMenu(editingMenu, app) },
                    onUpdateShortcut = onUpdateShortcut,
                    onMoveShortcut = onMoveShortcut,
                    onDeleteShortcut = onDeleteShortcut,
                    onPickMenuDefaultWallpaper = {
                        onPickMediaWallpaper(
                            WallpaperAssignScope.MENU_DEFAULT,
                            domainState.activeProfile?.id ?: ProfileIds.DEFAULT,
                            editingMenu.id
                        )
                    },
                    onClearMenuDefaultWallpaper = {
                        onClearWallpaperAtScope(
                            WallpaperAssignScope.MENU_DEFAULT,
                            domainState.activeProfile?.id ?: ProfileIds.DEFAULT,
                            editingMenu.id
                        )
                    },
                    onUpdateWallpaperEffects = onUpdateWallpaperEffects
                )
            }

            editingProfile != null -> {
                ProfileDetailEditorScreen(
                    profile = editingProfile,
                    profileSlots = domainState.slotsByProfileId[editingProfile.id].orEmpty(),
                    allMenus = domainState.allMenus,
                    triggers = domainState.triggersByProfileId[editingProfile.id].orEmpty(),
                    wallpapersById = domainState.wallpapersById,
                    contextSnapshot = domainState.contextSnapshot,
                    bondedBluetoothDevices = bondedBluetoothDevices,
                    onBack = { editingProfileId = null },
                    onUpdateProfile = onUpdateProfile,
                    onDeleteProfile = {
                        onDeleteProfile(editingProfile.id)
                        editingProfileId = null
                    },
                    onSaveSlots = { newSlots -> onSaveProfileMenuSlots(editingProfile.id, newSlots) },
                    onEditMenu = { menu -> editingMenuId = menu.id },
                    onCreateNewMenuForProfile = { showCreateMenuDialogForProfile = editingProfile.id },
                    onSaveTriggerRule = onSaveTriggerRule,
                    onDeleteTriggerRule = onDeleteTriggerRule,
                    onRequestFineLocationPermission = onRequestFineLocationPermission,
                    onRequestBluetoothPermission = onRequestBluetoothPermission,
                    onPickWallpaper = onPickMediaWallpaper,
                    onSetSystemWallpaper = onSetSystemWallpaper,
                    onClearWallpaper = onClearWallpaperAtScope,
                    onUpdateWallpaperEffects = onUpdateWallpaperEffects
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                ) {
                    Spacer(modifier = Modifier.height(20.dp))

                    // Top Settings Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = onCloseSettings) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to Home",
                                tint = palette.primaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "settings".zuneCased(),
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.primaryText
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Zune Sub-Pivot Tab Bar
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SettingsTab.entries.forEach { tab ->
                            val isSelected = activeTab == tab
                            Column(
                                modifier = Modifier
                                    .clickable { activeTab = tab }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = tab.title.zuneCased(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) palette.primaryText else palette.dimmedPivotText
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(36.dp)
                                            .height(2.5.dp)
                                            .background(palette.primaryAccent)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    when (activeTab) {
                        SettingsTab.PROFILES -> {
                            ProfilesPriorityTab(
                                profiles = domainState.allProfiles,
                                slotsByProfileId = domainState.slotsByProfileId,
                                menusById = domainState.allMenus.associateBy { it.id },
                                triggersByProfileId = domainState.triggersByProfileId,
                                onSelectProfile = { editingProfileId = it.id },
                                onMovePriority = onMoveProfilePriority,
                                onCreateProfileClick = { showCreateProfileDialog = true }
                            )
                        }

                        SettingsTab.MENUS -> {
                            MenuLibraryTab(
                                menus = domainState.allMenus,
                                profiles = domainState.allProfiles,
                                slotsByProfileId = domainState.slotsByProfileId,
                                shortcutsByMenuId = domainState.shortcutsByMenuId,
                                onSelectMenu = { editingMenuId = it.id },
                                onDuplicateMenu = onDuplicateMenu,
                                onCreateMenuClick = { showCreateStandaloneMenuDialog = true }
                            )
                        }

                        SettingsTab.DISPLAY_WEATHER -> {
                            DisplayAndWeatherTab(
                                domainState = domainState,
                                onToggleShowProfileBadge = onToggleShowProfileBadge,
                                onToggleWrapAroundPivots = onToggleWrapAroundPivots,
                                onToggleForceLowercase = onToggleForceLowercase,
                                onToggleShowWeatherOnHome = onToggleShowWeatherOnHome,
                                onToggleShowWeatherInSleep = onToggleShowWeatherInSleep,
                                onOpenWeatherSheet = onOpenWeatherSheet,
                                onRequestDefaultHomeRole = onRequestDefaultHomeRole
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateProfileDialog) {
        CreateProfileDialog(
            onCreate = onCreateProfile,
            onDismiss = { showCreateProfileDialog = false }
        )
    }

    if (showCreateMenuDialogForProfile != null) {
        val targetProfileId = showCreateMenuDialogForProfile!!
        CreateMenuDialog(
            onCreate = { title, type ->
                onCreateMenu(title, type, targetProfileId)
            },
            onDismiss = { showCreateMenuDialogForProfile = null }
        )
    }

    if (showCreateStandaloneMenuDialog) {
        CreateMenuDialog(
            onCreate = { title, type ->
                onCreateMenu(title, type, null)
            },
            onDismiss = { showCreateStandaloneMenuDialog = false }
        )
    }
}

@Composable
private fun ProfilesPriorityTab(
    profiles: List<ProfileEntity>,
    slotsByProfileId: Map<String, List<ProfileMenuSlotEntity>>,
    menusById: Map<String, MenuEntity>,
    triggersByProfileId: Map<String, List<TriggerRuleEntity>>,
    onSelectProfile: (ProfileEntity) -> Unit,
    onMovePriority: (ProfileEntity, Int) -> Unit,
    onCreateProfileClick: () -> Unit
) {
    val palette = ZuneTheme.palette
    val ordered = remember(profiles) { profiles.sortedBy { it.priorityRank } }
    val nonDefault = remember(ordered) { ordered.filter { it.id != ProfileIds.DEFAULT } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "priority order (top matches first; default is fallback)".zuneCased(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCreateProfileClick,
                border = BorderStroke(1.dp, palette.primaryAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ create custom profile".zuneCased(), color = palette.primaryAccent)
            }
        }

        items(items = ordered, key = { it.id }) { profile ->
            val pPalette = ZunePalettes.forPreset(profile.themePreset, profile.forcePureOledBlack)
            val menuStripText = slotsByProfileId[profile.id].orEmpty()
                .sortedBy { it.sortOrder }
                .mapNotNull { slot ->
                    val title = menusById[slot.menuId]?.title ?: return@mapNotNull null
                    if (slot.isPrimaryLanding) "★ $title" else title
                }
                .joinToString(" → ")

            val triggerSummary = if (profile.id == ProfileIds.DEFAULT) {
                "fallback profile (always lowest priority)"
            } else {
                val rules = triggersByProfileId[profile.id].orEmpty().filter { it.isEnabled }
                if (rules.isEmpty()) "manual only (no enabled triggers)"
                else rules.joinToString(" · ") { TriggerEvaluator.summarizeRule(it) }
            }

            val nonDefaultIdx = nonDefault.indexOfFirst { it.id == profile.id }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.borderHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectProfile(profile) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(pPalette.primaryAccent)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.name.zuneCased(),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText
                        )
                        Text(
                            text = triggerSummary.zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primaryAccent
                        )
                        if (menuStripText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "menus: $menuStripText".zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                        }
                    }

                    if (profile.id != ProfileIds.DEFAULT) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TextButton(
                                onClick = { onMovePriority(profile, -1) },
                                enabled = nonDefaultIdx > 0
                            ) {
                                Text("↑", color = palette.primaryText)
                            }
                            TextButton(
                                onClick = { onMovePriority(profile, +1) },
                                enabled = nonDefaultIdx in 0 until nonDefault.lastIndex
                            ) {
                                Text("↓", color = palette.primaryText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuLibraryTab(
    menus: List<MenuEntity>,
    profiles: List<ProfileEntity>,
    slotsByProfileId: Map<String, List<ProfileMenuSlotEntity>>,
    shortcutsByMenuId: Map<String, List<MenuShortcutEntity>>,
    onSelectMenu: (MenuEntity) -> Unit,
    onDuplicateMenu: (MenuEntity) -> Unit,
    onCreateMenuClick: () -> Unit
) {
    val palette = ZuneTheme.palette

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "reusable menus · assign any menu to one or multiple profiles".zuneCased(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCreateMenuClick,
                border = BorderStroke(1.dp, palette.primaryAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ create reusable menu".zuneCased(), color = palette.primaryAccent)
            }
        }

        items(items = menus, key = { it.id }) { menu ->
            val usedInProfiles = profiles.filter { p ->
                slotsByProfileId[p.id].orEmpty().any { it.menuId == menu.id }
            }.map { it.name }

            val detailLine = when (menu.type) {
                MenuType.SHORTCUT_LIST -> "${shortcutsByMenuId[menu.id].orEmpty().size} shortcuts"
                MenuType.WIDGET_PAGE -> if (menu.appWidgetId != null) "widget bound" else "widget unbound"
                MenuType.ALL_APPS -> "built-in searchable a–z app index"
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.borderHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMenu(menu) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = menu.title.zuneCased(),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText
                        )
                        Text(
                            text = "${menu.type.displayName} · $detailLine".zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primaryAccent
                        )
                        Text(
                            text = ("assigned to: " + (usedInProfiles.takeIf { it.isNotEmpty() }
                                ?.joinToString(", ") ?: "none")).zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText
                        )
                    }

                    if (menu.type == MenuType.SHORTCUT_LIST) {
                        TextButton(onClick = { onDuplicateMenu(menu) }) {
                            Text("duplicate".zuneCased(), color = palette.primaryAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisplayAndWeatherTab(
    domainState: LauncherDomainState,
    onToggleShowProfileBadge: (Boolean) -> Unit,
    onToggleWrapAroundPivots: (Boolean) -> Unit,
    onToggleForceLowercase: (Boolean) -> Unit,
    onToggleShowWeatherOnHome: (Boolean) -> Unit,
    onToggleShowWeatherInSleep: (Boolean) -> Unit,
    onOpenWeatherSheet: () -> Unit,
    onRequestDefaultHomeRole: () -> Unit
) {
    val palette = ZuneTheme.palette
    val prefs = domainState.prefs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            OutlinedButton(
                onClick = onRequestDefaultHomeRole,
                border = BorderStroke(1.dp, palette.primaryAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("set sierra launcher as default home app".zuneCased(), color = palette.primaryAccent)
            }
        }

        item {
            Text(
                text = "home header & navigation".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
        }

        item {
            SettingsToggleRow(
                title = "show active profile indicator badge",
                subtitle = "hidden by default. tip: long-press the clock/weather header anytime to switch profiles.",
                checked = prefs.showActiveProfileBadge,
                onCheckedChange = onToggleShowProfileBadge
            )
        }

        item {
            SettingsToggleRow(
                title = "circular wrap-around pivots",
                subtitle = "swiping left from the first menu wraps directly to the rightmost menu (classic zune pivot).",
                checked = prefs.wrapAroundPivots,
                onCheckedChange = onToggleWrapAroundPivots
            )
        }

        item {
            SettingsToggleRow(
                title = "force lowercase zune typography",
                subtitle = "renders headers, shortcuts, and app names in authentic zune hd lowercase.",
                checked = prefs.forceLowercaseLabels,
                onCheckedChange = onToggleForceLowercase
            )
        }

        item {
            HorizontalDivider(color = palette.borderHairline)
        }

        item {
            Text(
                text = "home weather indicator".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
        }

        item {
            SettingsToggleRow(
                title = "show weather on primary home menu",
                subtitle = "displays forecasted daily weather icon, current temp, high, and low.",
                checked = prefs.showWeatherOnHome,
                onCheckedChange = onToggleShowWeatherOnHome
            )
        }

        item {
            SettingsToggleRow(
                title = "show weather in sleep mode",
                subtitle = "renders weather in pure monochrome white on solid oled black during sleep.",
                checked = prefs.showWeatherInSleepMode,
                onCheckedChange = onToggleShowWeatherInSleep
            )
        }

        item {
            OutlinedButton(
                onClick = onOpenWeatherSheet,
                border = BorderStroke(1.dp, palette.borderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                val locLabel = prefs.weatherCityLabel ?: "not configured"
                Text("weather location, units & tap app ($locLabel)".zuneCased(), color = palette.primaryText)
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = ZuneTheme.palette
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.borderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.zuneCased(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.primaryText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle.zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileDetailEditorScreen(
    profile: ProfileEntity,
    profileSlots: List<ProfileMenuSlotEntity>,
    allMenus: List<MenuEntity>,
    triggers: List<TriggerRuleEntity>,
    wallpapersById: Map<String, WallpaperAssetEntity>,
    contextSnapshot: com.sierra.launcher.domain.context.ContextSnapshot,
    bondedBluetoothDevices: List<BtDeviceIdentifier>,
    onBack: () -> Unit,
    onUpdateProfile: (ProfileEntity) -> Unit,
    onDeleteProfile: () -> Unit,
    onSaveSlots: (List<ProfileMenuSlotEntity>) -> Unit,
    onEditMenu: (MenuEntity) -> Unit,
    onCreateNewMenuForProfile: () -> Unit,
    onSaveTriggerRule: (TriggerRuleEntity) -> Unit,
    onDeleteTriggerRule: (Long) -> Unit,
    onRequestFineLocationPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onPickWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onSetSystemWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onClearWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onUpdateWallpaperEffects: (String, Float, Float) -> Unit
) {
    val palette = ZuneTheme.palette
    val menusById = remember(allMenus) { allMenus.associateBy { it.id } }
    val orderedSlots = remember(profileSlots) { profileSlots.sortedBy { it.sortOrder } }
    val unassignedMenus = remember(allMenus, orderedSlots) {
        val assignedIds = orderedSlots.map { it.menuId }.toSet()
        allMenus.filter { it.id !in assignedIds }
    }

    var nameInput by remember(profile.id, profile.name) { mutableStateOf(profile.name) }
    var showAddTriggerDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<TriggerRuleEntity?>(null) }

    val baseWallpaper = profile.baseWallpaperId?.let(wallpapersById::get)
    var baseScrim by remember(baseWallpaper?.id) {
        mutableFloatStateOf(baseWallpaper?.scrimAlpha ?: 0.45f)
    }
    var baseBlur by remember(baseWallpaper?.id) {
        mutableFloatStateOf(baseWallpaper?.blurRadiusDp ?: 0f)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.primaryText
                        )
                    }
                    Text(
                        text = profile.name.zuneCased(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.primaryText
                    )
                }

                if (!profile.isBuiltIn && profile.id != ProfileIds.DEFAULT) {
                    IconButton(onClick = onDeleteProfile) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete profile",
                            tint = palette.secondaryAccent
                        )
                    }
                }
            }
        }

        // Profile Name & Enable Switch
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("profile name".zuneCased()) },
                    enabled = profile.id != ProfileIds.DEFAULT,
                    modifier = Modifier.weight(1f)
                )
                if (profile.id != ProfileIds.DEFAULT && nameInput.trim().isNotEmpty() && nameInput.trim() != profile.name) {
                    OutlinedButton(onClick = { onUpdateProfile(profile.copy(name = nameInput.trim())) }) {
                        Text("rename".zuneCased())
                    }
                }
            }
        }

        if (profile.id != ProfileIds.DEFAULT) {
            item {
                SettingsToggleRow(
                    title = "enable automatic trigger activation",
                    subtitle = "when off, this profile can still be activated via manual override.",
                    checked = profile.isEnabled,
                    onCheckedChange = { onUpdateProfile(profile.copy(isEnabled = it)) }
                )
            }
        }

        // Theme & OLED Override
        item {
            Text(
                text = "theme & accent palette".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThemePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = profile.themePreset == preset,
                        onClick = {
                            onUpdateProfile(
                                profile.copy(
                                    themePreset = preset,
                                    forcePureOledBlack = if (preset == ThemePreset.OLED_BW) true else profile.forcePureOledBlack
                                )
                            )
                        },
                        label = { Text(preset.displayName.zuneCased()) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SettingsToggleRow(
                title = "force pure oled black (#000000)",
                subtitle = "suppresses all profile and menu wallpapers to true zero-emission black while this profile is active.",
                checked = profile.forcePureOledBlack,
                onCheckedChange = { onUpdateProfile(profile.copy(forcePureOledBlack = it)) }
            )
        }

        // Profile Base Wallpaper
        item {
            HorizontalDivider(color = palette.borderHairline)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "profile base wallpaper".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
            Text(
                text = "used by menus in '${profile.name}' that don't have a menu wallpaper override."
                    .zuneCased(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.secondaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onPickWallpaper(WallpaperAssignScope.PROFILE_BASE, profile.id, null) },
                    border = BorderStroke(1.dp, palette.primaryAccent)
                ) {
                    Text("pick image / gif / video".zuneCased(), color = palette.primaryAccent)
                }
                OutlinedButton(
                    onClick = { onSetSystemWallpaper(WallpaperAssignScope.PROFILE_BASE, profile.id, null) }
                ) {
                    Text("system".zuneCased())
                }
                if (baseWallpaper != null) {
                    TextButton(
                        onClick = { onClearWallpaper(WallpaperAssignScope.PROFILE_BASE, profile.id, null) }
                    ) {
                        Text("clear".zuneCased(), color = palette.secondaryAccent)
                    }
                }
            }
            if (baseWallpaper != null && baseWallpaper.kind != WallpaperKind.SOLID_COLOR) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "dimming scrim: ${(baseScrim * 100).roundToInt()}%".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )
                Slider(
                    value = baseScrim,
                    onValueChange = {
                        baseScrim = it
                        onUpdateWallpaperEffects(baseWallpaper.id, baseScrim, baseBlur)
                    },
                    valueRange = 0f..0.85f
                )
                if (baseWallpaper.kind != WallpaperKind.SYSTEM_WALLPAPER) {
                    Text(
                        text = "blur: ${baseBlur.roundToInt()} dp".zuneCased(),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                    Slider(
                        value = baseBlur,
                        onValueChange = {
                            baseBlur = it
                            onUpdateWallpaperEffects(baseWallpaper.id, baseScrim, baseBlur)
                        },
                        valueRange = 0f..24f
                    )
                }
            }
        }

        // Left-to-Right Menu Strip Builder
        item {
            HorizontalDivider(color = palette.borderHairline)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "left-to-right menus (★ = primary home landing)".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
            Text(
                text = "order menus left-to-right. tap ★ to set which menu opens on home press and hosts the clock/weather header."
                    .zuneCased(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.secondaryText
            )
        }

        itemsIndexed(
            items = orderedSlots,
            key = { _, s -> s.menuId }
        ) { idx, slot ->
            val menu = menusById[slot.menuId] ?: return@itemsIndexed
            val hasSlotWallpaper = slot.overrideWallpaperId != null

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.cardSurface,
                border = BorderStroke(
                    1.dp,
                    if (slot.isPrimaryLanding) palette.primaryAccent else palette.borderHairline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                val updated = orderedSlots.map {
                                    it.copy(isPrimaryLanding = it.menuId == slot.menuId)
                                }
                                onSaveSlots(updated)
                            }
                        ) {
                            Icon(
                                imageVector = if (slot.isPrimaryLanding) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Set Primary Landing Menu",
                                tint = if (slot.isPrimaryLanding) palette.primaryAccent else palette.secondaryText
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onEditMenu(menu) }
                        ) {
                            Text(
                                text = "${idx + 1}. ${menu.title}".zuneCased(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.primaryText
                            )
                            Text(
                                text = (menu.type.displayName + if (hasSlotWallpaper) " · custom wallpaper" else "")
                                    .zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasSlotWallpaper) palette.primaryAccent else palette.secondaryText
                            )
                        }

                        TextButton(
                            onClick = {
                                if (idx > 0) {
                                    val mutable = orderedSlots.toMutableList()
                                    val item = mutable.removeAt(idx)
                                    mutable.add(idx - 1, item)
                                    onSaveSlots(mutable)
                                }
                            },
                            enabled = idx > 0
                        ) {
                            Text("←")
                        }

                        TextButton(
                            onClick = {
                                if (idx < orderedSlots.lastIndex) {
                                    val mutable = orderedSlots.toMutableList()
                                    val item = mutable.removeAt(idx)
                                    mutable.add(idx + 1, item)
                                    onSaveSlots(mutable)
                                }
                            },
                            enabled = idx < orderedSlots.lastIndex
                        ) {
                            Text("→")
                        }

                        if (menu.id != MenuIds.ALL_APPS && !menu.isSystemSingleton) {
                            TextButton(
                                onClick = {
                                    val remaining = orderedSlots.filterNot { it.menuId == menu.id }
                                    onSaveSlots(remaining)
                                }
                            ) {
                                Text("×", color = palette.secondaryAccent)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp)
                    ) {
                        TextButton(onClick = { onEditMenu(menu) }) {
                            Text("edit menu".zuneCased(), color = palette.primaryAccent)
                        }
                        TextButton(
                            onClick = {
                                onPickWallpaper(
                                    WallpaperAssignScope.PROFILE_MENU_SLOT,
                                    profile.id,
                                    menu.id
                                )
                            }
                        ) {
                            Text("set wallpaper".zuneCased(), color = palette.primaryText)
                        }
                        if (hasSlotWallpaper) {
                            TextButton(
                                onClick = {
                                    onClearWallpaper(
                                        WallpaperAssignScope.PROFILE_MENU_SLOT,
                                        profile.id,
                                        menu.id
                                    )
                                }
                            ) {
                                Text("clear wallpaper".zuneCased(), color = palette.secondaryAccent)
                            }
                        }
                    }
                }
            }
        }

        // Attach Reusable Menu or Create New Menu
        item {
            if (unassignedMenus.isNotEmpty()) {
                Text(
                    text = "attach existing menu from library:".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    unassignedMenus.forEach { menu ->
                        OutlinedButton(
                            onClick = {
                                val next = orderedSlots.toMutableList()
                                // Insert right before All Apps by default for intuitive left-to-right flow
                                val allAppsIdx = next.indexOfFirst { it.menuId == MenuIds.ALL_APPS }
                                val insertPos = if (allAppsIdx >= 0) allAppsIdx else next.size
                                next.add(
                                    insertPos,
                                    ProfileMenuSlotEntity(
                                        profileId = profile.id,
                                        menuId = menu.id,
                                        sortOrder = insertPos,
                                        isPrimaryLanding = false
                                    )
                                )
                                onSaveSlots(next)
                            }
                        ) {
                            Text("+ ${menu.title}".zuneCased())
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            OutlinedButton(
                onClick = onCreateNewMenuForProfile,
                border = BorderStroke(1.dp, palette.primaryAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ create & insert new menu".zuneCased(), color = palette.primaryAccent)
            }
        }

        // Contextual Triggers Section (for non-Default profiles)
        if (profile.id != ProfileIds.DEFAULT) {
            item {
                HorizontalDivider(color = palette.borderHairline)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "contextual triggers".zuneCased(),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.primaryText
                )

                if (triggers.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TriggerCombineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = profile.combineMode == mode,
                                onClick = { onUpdateProfile(profile.copy(combineMode = mode)) },
                                label = { Text(mode.displayName.zuneCased()) }
                            )
                        }
                    }
                }
            }

            items(items = triggers, key = { it.id }) { rule ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingRule = rule }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = TriggerEvaluator.summarizeRule(rule).zuneCased(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.primaryText
                            )
                            Text(
                                text = rule.type.displayName.zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                        }
                        Switch(
                            checked = rule.isEnabled,
                            onCheckedChange = { enabled ->
                                // Trigger JIT permission request if user flips on Wi-Fi or Bluetooth rule without permission
                                if (enabled && rule.type == com.sierra.launcher.data.db.TriggerType.WIFI_SSID &&
                                    !contextSnapshot.hasFineLocationPermission
                                ) {
                                    onRequestFineLocationPermission()
                                }
                                if (enabled && rule.type == com.sierra.launcher.data.db.TriggerType.BLUETOOTH_DEVICE &&
                                    !contextSnapshot.hasBluetoothConnectPermission
                                ) {
                                    onRequestBluetoothPermission()
                                }
                                onSaveTriggerRule(rule.copy(isEnabled = enabled))
                            }
                        )
                        IconButton(onClick = { onDeleteTriggerRule(rule.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete trigger",
                                tint = palette.secondaryAccent
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showAddTriggerDialog = true },
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ add trigger (wi-fi, schedule, bluetooth, charging)".zuneCased(), color = palette.primaryAccent)
                }
            }
        }
    }

    if (showAddTriggerDialog || editingRule != null) {
        TriggerEditorDialog(
            profileId = profile.id,
            existingRule = editingRule,
            contextSnapshot = contextSnapshot,
            bondedBluetoothDevices = bondedBluetoothDevices,
            onRequestFineLocationPermission = onRequestFineLocationPermission,
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onSaveRule = onSaveTriggerRule,
            onDismiss = {
                showAddTriggerDialog = false
                editingRule = null
            }
        )
    }
}

@Composable
private fun MenuDetailEditorScreen(
    menu: MenuEntity,
    shortcuts: List<MenuShortcutEntity>,
    assignedProfiles: List<ProfileEntity>,
    wallpapersById: Map<String, WallpaperAssetEntity>,
    activeProfileIdForWallpaperContext: String,
    installedApps: List<InstalledApp>,
    onBack: () -> Unit,
    onUpdateMenu: (MenuEntity) -> Unit,
    onDuplicateMenu: (MenuEntity) -> Unit,
    onDeleteMenu: () -> Unit,
    onOpenWidgetPicker: () -> Unit,
    onAddShortcut: (InstalledApp) -> Unit,
    onUpdateShortcut: (MenuShortcutEntity) -> Unit,
    onMoveShortcut: (MenuShortcutEntity, Int) -> Unit,
    onDeleteShortcut: (MenuShortcutEntity) -> Unit,
    onPickMenuDefaultWallpaper: () -> Unit,
    onClearMenuDefaultWallpaper: () -> Unit,
    onUpdateWallpaperEffects: (String, Float, Float) -> Unit
) {
    val palette = ZuneTheme.palette
    var titleInput by remember(menu.id, menu.title) { mutableStateOf(menu.title) }
    var showAddAppPicker by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<MenuShortcutEntity?>(null) }

    val defaultWallpaper = menu.defaultWallpaperId?.let(wallpapersById::get)
    var wpScrim by remember(defaultWallpaper?.id) {
        mutableFloatStateOf(defaultWallpaper?.scrimAlpha ?: 0.45f)
    }
    var wpBlur by remember(defaultWallpaper?.id) {
        mutableFloatStateOf(defaultWallpaper?.blurRadiusDp ?: 0f)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.primaryText
                        )
                    }
                    Text(
                        text = "menu · ${menu.title}".zuneCased(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.primaryText
                    )
                }

                if (!menu.isSystemSingleton && menu.id != MenuIds.ALL_APPS) {
                    Row {
                        if (menu.type == MenuType.SHORTCUT_LIST) {
                            TextButton(onClick = { onDuplicateMenu(menu) }) {
                                Text("duplicate".zuneCased(), color = palette.primaryAccent)
                            }
                        }
                        IconButton(onClick = onDeleteMenu) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete menu",
                                tint = palette.secondaryAccent
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = ("assigned to profiles: " + (assignedProfiles.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ") { it.name } ?: "none")).zuneCased(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.primaryAccent
            )
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    singleLine = true,
                    label = { Text("pivot header title".zuneCased()) },
                    modifier = Modifier.weight(1f)
                )
                if (titleInput.trim().isNotEmpty() && titleInput.trim() != menu.title) {
                    OutlinedButton(onClick = { onUpdateMenu(menu.copy(title = titleInput.trim())) }) {
                        Text("save".zuneCased())
                    }
                }
            }
        }

        // Menu-Default Wallpaper
        item {
            HorizontalDivider(color = palette.borderHairline)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "menu default wallpaper".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
            Text(
                text = "carries with '${menu.title}' across profiles unless overridden on a specific profile."
                    .zuneCased(),
                style = MaterialTheme.typography.labelMedium,
                color = palette.secondaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPickMenuDefaultWallpaper,
                    border = BorderStroke(1.dp, palette.primaryAccent)
                ) {
                    Text("pick image / gif / video".zuneCased(), color = palette.primaryAccent)
                }
                if (defaultWallpaper != null) {
                    TextButton(onClick = onClearMenuDefaultWallpaper) {
                        Text("clear".zuneCased(), color = palette.secondaryAccent)
                    }
                }
            }
            if (defaultWallpaper != null && defaultWallpaper.kind != WallpaperKind.SOLID_COLOR) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "dimming scrim: ${(wpScrim * 100).roundToInt()}%".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )
                Slider(
                    value = wpScrim,
                    onValueChange = {
                        wpScrim = it
                        onUpdateWallpaperEffects(defaultWallpaper.id, wpScrim, wpBlur)
                    },
                    valueRange = 0f..0.85f
                )
                if (defaultWallpaper.kind != WallpaperKind.SYSTEM_WALLPAPER) {
                    Text(
                        text = "blur: ${wpBlur.roundToInt()} dp".zuneCased(),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText
                    )
                    Slider(
                        value = wpBlur,
                        onValueChange = {
                            wpBlur = it
                            onUpdateWallpaperEffects(defaultWallpaper.id, wpScrim, wpBlur)
                        },
                        valueRange = 0f..24f
                    )
                }
            }
        }

        // Shortcuts or Widget Config
        if (menu.type == MenuType.SHORTCUT_LIST) {
            item {
                HorizontalDivider(color = palette.borderHairline)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "shortcuts (${shortcuts.size})".zuneCased(),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primaryText
                    )
                    OutlinedButton(
                        onClick = { showAddAppPicker = true },
                        border = BorderStroke(1.dp, palette.primaryAccent)
                    ) {
                        Text("+ add shortcut".zuneCased(), color = palette.primaryAccent)
                    }
                }
            }

            itemsIndexed(items = shortcuts, key = { _, s -> s.id }) { idx, shortcut ->
                val targetLabel = installedApps.firstOrNull {
                    it.packageName == shortcut.packageName
                }?.label ?: shortcut.packageName

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingShortcut = shortcut }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shortcut.customLabel.zuneCased(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.primaryText
                            )
                            Text(
                                text = "launches: $targetLabel".zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                        }
                        TextButton(
                            onClick = { onMoveShortcut(shortcut, -1) },
                            enabled = idx > 0
                        ) { Text("↑") }
                        TextButton(
                            onClick = { onMoveShortcut(shortcut, +1) },
                            enabled = idx < shortcuts.lastIndex
                        ) { Text("↓") }
                        IconButton(onClick = { onDeleteShortcut(shortcut) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Remove shortcut",
                                tint = palette.secondaryAccent
                            )
                        }
                    }
                }
            }
        } else if (menu.type == MenuType.WIDGET_PAGE) {
            item {
                HorizontalDivider(color = palette.borderHairline)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenWidgetPicker,
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val label = if (menu.appWidgetId != null) "change bound widget..." else "bind widget..."
                    Text(label.zuneCased())
                }
            }
        }
    }

    if (showAddAppPicker) {
        AppPickerDialog(
            title = "add shortcut to ${menu.title}",
            installedApps = installedApps,
            onSelectApp = { app ->
                if (app != null) onAddShortcut(app)
            },
            onDismiss = { showAddAppPicker = false }
        )
    }

    if (editingShortcut != null) {
        ShortcutActionSheet(
            menu = menu,
            shortcut = editingShortcut!!,
            menuShortcuts = shortcuts,
            sharedProfileCount = assignedProfiles.size,
            installedApps = installedApps,
            onSaveShortcut = onUpdateShortcut,
            onMoveShortcut = onMoveShortcut,
            onDeleteShortcut = onDeleteShortcut,
            onAddAnotherShortcut = { showAddAppPicker = true },
            onDismiss = { editingShortcut = null }
        )
    }
}

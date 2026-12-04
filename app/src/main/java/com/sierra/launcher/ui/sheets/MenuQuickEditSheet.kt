package com.sierra.launcher.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.WallpaperAssetEntity
import com.sierra.launcher.data.db.WallpaperKind
import com.sierra.launcher.data.wallpaper.WallpaperAssignScope
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import com.sierra.launcher.ui.widget.CandidateWidgetProvider
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuQuickEditSheet(
    activeProfile: ProfileEntity,
    resolvedSlot: ResolvedMenuSlot,
    wallpapersById: Map<String, WallpaperAssetEntity>,
    onOpenProfileSwitcher: () -> Unit,
    onAddShortcutToMenu: (MenuEntity) -> Unit,
    onDuplicateMenu: (MenuEntity) -> Unit,
    onOpenWidgetPicker: (MenuEntity) -> Unit,
    onPickMediaWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onSetSystemWallpaper: (WallpaperAssignScope, String, String?) -> Unit,
    onClearWallpaperAtScope: (WallpaperAssignScope, String, String?) -> Unit,
    onUpdateWallpaperEffects: (String, Float, Float) -> Unit,
    onOpenProfileMenuEditor: (ProfileEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    val menu = resolvedSlot.menu

    var selectedScope by remember { mutableStateOf(WallpaperAssignScope.PROFILE_MENU_SLOT) }

    val scopedAssetId = when (selectedScope) {
        WallpaperAssignScope.PROFILE_MENU_SLOT -> resolvedSlot.slot.overrideWallpaperId
        WallpaperAssignScope.MENU_DEFAULT -> menu.defaultWallpaperId
        WallpaperAssignScope.PROFILE_BASE -> activeProfile.baseWallpaperId
    }
    val scopedAsset = scopedAssetId?.let(wallpapersById::get)

    var scrimSlider by remember(scopedAsset?.id) {
        mutableFloatStateOf(scopedAsset?.scrimAlpha ?: 0.45f)
    }
    var blurSlider by remember(scopedAsset?.id) {
        mutableFloatStateOf(scopedAsset?.blurRadiusDp ?: 0f)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetSurface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${menu.title} · ${activeProfile.name}".zuneCased(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenProfileSwitcher()
                    }
                ) {
                    Text("switch profile".zuneCased(), color = palette.primaryAccent)
                }
            }

            // Menu-type specific quick actions
            if (menu.type == MenuType.SHORTCUT_LIST) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onAddShortcutToMenu(menu)
                        },
                        border = BorderStroke(1.dp, palette.primaryAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ add shortcut".zuneCased(), color = palette.primaryAccent)
                    }
                    OutlinedButton(
                        onClick = {
                            onDuplicateMenu(menu)
                            onDismiss()
                        },
                        border = BorderStroke(1.dp, palette.borderHairline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("duplicate menu".zuneCased(), color = palette.primaryText)
                    }
                }
            } else if (menu.type == MenuType.WIDGET_PAGE) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenWidgetPicker(menu)
                    },
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("choose / change widget...".zuneCased(), color = palette.primaryAccent)
                }
            }

            HorizontalDivider(color = palette.borderHairline)

            // 3-Tier Wallpaper Picker & Effects
            Text(
                text = "wallpaper & animated background".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )

            if (activeProfile.forcePureOledBlack) {
                Text(
                    text = "note: '${activeProfile.name}' has 'force pure oled black' enabled in profile settings, which suppresses wallpapers while active."
                        .zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryAccent
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = selectedScope == WallpaperAssignScope.PROFILE_MENU_SLOT,
                    onClick = { selectedScope = WallpaperAssignScope.PROFILE_MENU_SLOT },
                    label = { Text("${activeProfile.name} × ${menu.title}".zuneCased()) }
                )
                FilterChip(
                    selected = selectedScope == WallpaperAssignScope.MENU_DEFAULT,
                    onClick = { selectedScope = WallpaperAssignScope.MENU_DEFAULT },
                    label = { Text("${menu.title} default".zuneCased()) }
                )
                FilterChip(
                    selected = selectedScope == WallpaperAssignScope.PROFILE_BASE,
                    onClick = { selectedScope = WallpaperAssignScope.PROFILE_BASE },
                    label = { Text("${activeProfile.name} base".zuneCased()) }
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onPickMediaWallpaper(selectedScope, activeProfile.id, menu.id)
                    },
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("pick image / gif / video".zuneCased(), color = palette.primaryAccent)
                }

                OutlinedButton(
                    onClick = {
                        onSetSystemWallpaper(selectedScope, activeProfile.id, menu.id)
                    },
                    border = BorderStroke(1.dp, palette.borderHairline)
                ) {
                    Text("system".zuneCased(), color = palette.primaryText)
                }
            }

            if (scopedAsset != null) {
                Text(
                    text = "active at this level: ${scopedAsset.kind.displayName}".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryAccent
                )

                if (scopedAsset.kind != WallpaperKind.SOLID_COLOR) {
                    Column {
                        Text(
                            text = "dimming scrim: ${(scrimSlider * 100).roundToInt()}%".zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText
                        )
                        Slider(
                            value = scrimSlider,
                            onValueChange = {
                                scrimSlider = it
                                onUpdateWallpaperEffects(scopedAsset.id, scrimSlider, blurSlider)
                            },
                            valueRange = 0f..0.85f
                        )
                    }

                    if (scopedAsset.kind != WallpaperKind.SYSTEM_WALLPAPER) {
                        Column {
                            Text(
                                text = "blur: ${blurSlider.roundToInt()} dp".zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                            Slider(
                                value = blurSlider,
                                onValueChange = {
                                    blurSlider = it
                                    onUpdateWallpaperEffects(scopedAsset.id, scrimSlider, blurSlider)
                                },
                                valueRange = 0f..24f
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onClearWallpaperAtScope(selectedScope, activeProfile.id, menu.id)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.secondaryAccent),
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("clear wallpaper at this level".zuneCased())
                }
            } else {
                Text(
                    text = "no custom wallpaper set at this level (inherits fallback / zune obsidian)."
                        .zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )
            }

            HorizontalDivider(color = palette.borderHairline)

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenProfileMenuEditor(activeProfile)
                    }
                ) {
                    Text("reorder '${activeProfile.name}' menus →".zuneCased(), color = palette.primaryAccent)
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    }
                ) {
                    Text("all settings".zuneCased(), color = palette.secondaryText)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun WidgetPickerDialog(
    menu: MenuEntity,
    providers: List<CandidateWidgetProvider>,
    onSelectProvider: (CandidateWidgetProvider) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sheetSurface,
            border = BorderStroke(1.dp, palette.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "choose widget for ${menu.title}".zuneCased(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (providers.isEmpty()) {
                    Text(
                        text = "no app widgets found on this device.".zuneCased(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = providers,
                            key = { it.info.provider.flattenToString() }
                        ) { candidate ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (candidate.isGoogleCalendar) palette.primaryAccent else palette.borderHairline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectProvider(candidate)
                                        onDismiss()
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = candidate.widgetLabel.zuneCased(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = candidate.appLabel.zuneCased(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (candidate.isGoogleCalendar) {
                                            palette.primaryAccent
                                        } else {
                                            palette.secondaryText
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("cancel".zuneCased(), color = palette.secondaryText)
                    }
                }
            }
        }
    }
}

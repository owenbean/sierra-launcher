package com.sierra.launcher.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutActionSheet(
    menu: MenuEntity,
    shortcut: MenuShortcutEntity,
    menuShortcuts: List<MenuShortcutEntity>,
    sharedProfileCount: Int,
    installedApps: List<InstalledApp>,
    onSaveShortcut: (MenuShortcutEntity) -> Unit,
    onMoveShortcut: (MenuShortcutEntity, Int) -> Unit,
    onDeleteShortcut: (MenuShortcutEntity) -> Unit,
    onAddAnotherShortcut: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    var customLabel by remember(shortcut.id) { mutableStateOf(shortcut.customLabel) }
    var targetPkg by remember(shortcut.id) { mutableStateOf(shortcut.packageName) }
    var targetActivity by remember(shortcut.id) { mutableStateOf(shortcut.activityName) }
    var targetUserSerial by remember(shortcut.id) { androidx.compose.runtime.mutableLongStateOf(shortcut.userSerialNumber) }
    var showAppPicker by remember { mutableStateOf(false) }

    val targetAppLabel = remember(targetPkg, installedApps) {
        installedApps.firstOrNull { it.packageName == targetPkg }?.label ?: targetPkg
    }

    val currentIdx = menuShortcuts.indexOfFirst { it.id == shortcut.id }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "edit shortcut · ${menu.title}".zuneCased(),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText
            )

            if (sharedProfileCount > 1) {
                Text(
                    text = "shared menu: updates across $sharedProfileCount profiles".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryAccent
                )
            }

            OutlinedTextField(
                value = customLabel,
                onValueChange = { customLabel = it },
                singleLine = true,
                label = { Text("display name".zuneCased()) },
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.borderHairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAppPicker = true }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "launches app".zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText
                        )
                        Text(
                            text = targetAppLabel.zuneCased(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.primaryText
                        )
                    }
                    Text(
                        text = "change".zuneCased(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.primaryAccent
                    )
                }
            }

            // Reorder controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onMoveShortcut(shortcut, -1) },
                    enabled = currentIdx > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("↑ move up".zuneCased())
                }
                OutlinedButton(
                    onClick = { onMoveShortcut(shortcut, +1) },
                    enabled = currentIdx >= 0 && currentIdx < menuShortcuts.lastIndex,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("↓ move down".zuneCased())
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onDeleteShortcut(shortcut)
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.secondaryAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("remove".zuneCased())
                }

                Button(
                    onClick = {
                        val cleaned = customLabel.trim().ifEmpty { targetAppLabel }
                        onSaveShortcut(
                            shortcut.copy(
                                customLabel = cleaned,
                                packageName = targetPkg,
                                activityName = targetActivity,
                                userSerialNumber = targetUserSerial
                            )
                        )
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("save".zuneCased())
                }
            }

            TextButton(
                onClick = {
                    onDismiss()
                    onAddAnotherShortcut()
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("+ add another shortcut to ${menu.title}".zuneCased(), color = palette.primaryAccent)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            title = "select target app",
            installedApps = installedApps,
            onSelectApp = { picked ->
                if (picked != null) {
                    val wasDefaultName = customLabel.equals(targetAppLabel, ignoreCase = true)
                    targetPkg = picked.packageName
                    targetActivity = picked.activityName
                    targetUserSerial = picked.userSerialNumber
                    if (wasDefaultName || customLabel.isBlank()) {
                        customLabel = picked.label
                    }
                }
            },
            onDismiss = { showAppPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAppsItemActionSheet(
    app: InstalledApp,
    availableMenus: List<MenuEntity>,
    onAddAppToMenu: (MenuEntity, InstalledApp) -> Unit,
    onOpenAppInfo: (InstalledApp) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    val shortcutMenus = remember(availableMenus) {
        availableMenus.filter { it.type == MenuType.SHORTCUT_LIST }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = app.label.zuneCased(),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelMedium,
                color = palette.secondaryText
            )

            Spacer(modifier = Modifier.height(4.dp))

            shortcutMenus.forEach { menu ->
                OutlinedButton(
                    onClick = {
                        onAddAppToMenu(menu, app)
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ add to '${menu.title}' menu".zuneCased(), color = palette.primaryText)
                }
            }

            TextButton(
                onClick = {
                    onOpenAppInfo(app)
                    onDismiss()
                }
            ) {
                Text("system app info".zuneCased(), color = palette.primaryAccent)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

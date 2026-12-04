package com.sierra.launcher.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sierra.launcher.data.db.ChargingMode
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.TriggerType
import com.sierra.launcher.domain.context.BtDeviceIdentifier
import com.sierra.launcher.domain.context.ContextSnapshot
import com.sierra.launcher.domain.engine.TriggerEvaluator
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased

@Composable
fun CreateProfileDialog(
    onCreate: (name: String, preset: ThemePreset) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    var name by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf(ThemePreset.AMBER_GOLD) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sheetSurface,
            border = BorderStroke(1.dp, palette.borderHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "new profile".zuneCased(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("profile name (e.g. commute, gym)".zuneCased()) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "accent theme".zuneCased(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.secondaryText
                )

                ThemePreset.entries.forEach { candidate ->
                    FilterChip(
                        selected = preset == candidate,
                        onClick = { preset = candidate },
                        label = { Text(candidate.displayName.zuneCased()) }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("cancel".zuneCased(), color = palette.secondaryText)
                    }
                    Button(
                        onClick = {
                            val trimmed = name.trim()
                            if (trimmed.isNotEmpty()) {
                                onCreate(trimmed, preset)
                                onDismiss()
                            }
                        },
                        enabled = name.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                    ) {
                        Text("create".zuneCased())
                    }
                }
            }
        }
    }
}

@Composable
fun CreateMenuDialog(
    initialType: MenuType = MenuType.SHORTCUT_LIST,
    onCreate: (title: String, type: MenuType) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(initialType) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sheetSurface,
            border = BorderStroke(1.dp, palette.borderHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "new reusable menu".zuneCased(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("menu header title (e.g. media, games)".zuneCased()) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == MenuType.SHORTCUT_LIST,
                        onClick = { type = MenuType.SHORTCUT_LIST },
                        label = { Text("shortcut list".zuneCased()) }
                    )
                    FilterChip(
                        selected = type == MenuType.WIDGET_PAGE,
                        onClick = { type = MenuType.WIDGET_PAGE },
                        label = { Text("widget page".zuneCased()) }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("cancel".zuneCased(), color = palette.secondaryText)
                    }
                    Button(
                        onClick = {
                            val trimmed = title.trim()
                            if (trimmed.isNotEmpty()) {
                                onCreate(trimmed, type)
                                onDismiss()
                            }
                        },
                        enabled = title.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                    ) {
                        Text("create".zuneCased())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerEditorDialog(
    profileId: String,
    existingRule: TriggerRuleEntity?,
    contextSnapshot: ContextSnapshot,
    bondedBluetoothDevices: List<BtDeviceIdentifier>,
    onRequestFineLocationPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onSaveRule: (TriggerRuleEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette
    val context = LocalContext.current

    var selectedType by remember(existingRule) {
        mutableStateOf(existingRule?.type ?: TriggerType.WIFI_SSID)
    }
    var wifiSsid by remember(existingRule) {
        mutableStateOf(existingRule?.wifiSsid.orEmpty())
    }
    var startHour by remember(existingRule) {
        mutableIntStateOf((existingRule?.startMinuteOfDay ?: (23 * 60)) / 60)
    }
    var startMinute by remember(existingRule) {
        mutableIntStateOf((existingRule?.startMinuteOfDay ?: (23 * 60)) % 60)
    }
    var endHour by remember(existingRule) {
        mutableIntStateOf((existingRule?.endMinuteOfDay ?: (6 * 60 + 30)) / 60)
    }
    var endMinute by remember(existingRule) {
        mutableIntStateOf((existingRule?.endMinuteOfDay ?: (6 * 60 + 30)) % 60)
    }
    var daysMask by remember(existingRule) {
        mutableIntStateOf(existingRule?.daysOfWeekMask ?: TriggerRuleEntity.ALL_DAYS_MASK)
    }
    var btName by remember(existingRule) {
        mutableStateOf(existingRule?.btDeviceName.orEmpty())
    }
    var btAddress by remember(existingRule) {
        mutableStateOf(existingRule?.btDeviceAddress)
    }
    var chargingMode by remember(existingRule) {
        mutableStateOf(existingRule?.chargingMode ?: ChargingMode.ANY_CHARGING)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.sheetSurface,
            border = BorderStroke(1.dp, palette.borderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = (if (existingRule == null) "add trigger" else "edit trigger").zuneCased(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText
                )

                // Trigger Type Selector
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TriggerType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.displayName.zuneCased()) }
                        )
                    }
                }

                when (selectedType) {
                    TriggerType.WIFI_SSID -> {
                        if (!contextSnapshot.hasFineLocationPermission) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.primaryAccent)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "android requires fine location permission to read the connected wi-fi network name (ssid)."
                                            .zuneCased(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.primaryText
                                    )
                                    OutlinedButton(onClick = onRequestFineLocationPermission) {
                                        Text("grant location permission".zuneCased(), color = palette.primaryAccent)
                                    }
                                }
                            }
                        } else if (!contextSnapshot.isLocationEnabled) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.secondaryAccent)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "system location is turned off — android hides wi-fi ssids until location is enabled."
                                            .zuneCased(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.primaryText
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }
                                        }
                                    ) {
                                        Text("open location settings".zuneCased(), color = palette.secondaryAccent)
                                    }
                                }
                            }
                        }

                        if (!contextSnapshot.connectedWifiSsid.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { wifiSsid = contextSnapshot.connectedWifiSsid },
                                border = BorderStroke(1.dp, palette.primaryAccent)
                            ) {
                                Text(
                                    "use current wi-fi (${contextSnapshot.connectedWifiSsid})".zuneCased(),
                                    color = palette.primaryAccent
                                )
                            }
                        }

                        OutlinedTextField(
                            value = wifiSsid,
                            onValueChange = { wifiSsid = it },
                            singleLine = true,
                            label = { Text("wi-fi network ssid".zuneCased()) },
                            placeholder = { Text("office-wifi".zuneCased()) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TriggerType.TIME_SCHEDULE -> {
                        val startTotal = startHour * 60 + startMinute
                        val endTotal = endHour * 60 + endMinute
                        Text(
                            text = "window: ${TriggerEvaluator.formatMinuteOfDay(startTotal)} – ${
                                TriggerEvaluator.formatMinuteOfDay(endTotal)
                            }${if (startTotal > endTotal) " (overnight)" else ""}".zuneCased(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.primaryAccent
                        )

                        TimeStepperRow(
                            label = "start",
                            hour = startHour,
                            minute = startMinute,
                            onHourChange = { startHour = (it + 24) % 24 },
                            onMinuteChange = { startMinute = (it + 60) % 60 }
                        )

                        TimeStepperRow(
                            label = "end",
                            hour = endHour,
                            minute = endMinute,
                            onHourChange = { endHour = (it + 24) % 24 },
                            onMinuteChange = { endMinute = (it + 60) % 60 }
                        )

                        Text(
                            text = "active days".zuneCased(),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryText
                        )

                        val dayNames = listOf("m", "t", "w", "t", "f", "s", "s")
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            dayNames.forEachIndexed { bitIdx, letter ->
                                val bit = 1 shl bitIdx
                                val selected = (daysMask and bit) != 0
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = daysMask xor bit
                                        if (next != 0) daysMask = next
                                    },
                                    label = { Text(letter.zuneCased()) }
                                )
                            }
                        }
                    }

                    TriggerType.BLUETOOTH_DEVICE -> {
                        if (!contextSnapshot.hasBluetoothConnectPermission) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.primaryAccent)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "grant nearby devices (bluetooth) permission to pick from paired headphones, cars, or watches."
                                            .zuneCased(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.primaryText
                                    )
                                    OutlinedButton(onClick = onRequestBluetoothPermission) {
                                        Text("grant bluetooth permission".zuneCased(), color = palette.primaryAccent)
                                    }
                                }
                            }
                        } else if (bondedBluetoothDevices.isNotEmpty()) {
                            Text(
                                text = "paired devices (tap to select)".zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryText
                            )
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(bondedBluetoothDevices) { dev ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = palette.cardSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (btAddress != null && btAddress == dev.address) {
                                                palette.primaryAccent
                                            } else {
                                                palette.borderHairline
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                btName = dev.name
                                                btAddress = dev.address
                                            }
                                    ) {
                                        Text(
                                            text = "${dev.name} (${dev.address ?: "paired"})".zuneCased(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.primaryText,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = btName,
                            onValueChange = {
                                btName = it
                                btAddress = null
                            },
                            singleLine = true,
                            label = { Text("bluetooth device name".zuneCased()) },
                            placeholder = { Text("wh-1000xm5 / car audio".zuneCased()) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TriggerType.CHARGING_STATE -> {
                        ChargingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = chargingMode == mode,
                                onClick = { chargingMode = mode },
                                label = { Text(mode.displayName.zuneCased()) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                val isSaveValid = when (selectedType) {
                    TriggerType.WIFI_SSID -> wifiSsid.trim().isNotEmpty()
                    TriggerType.TIME_SCHEDULE -> daysMask != 0
                    TriggerType.BLUETOOTH_DEVICE -> btName.trim().isNotEmpty() || !btAddress.isNullOrBlank()
                    TriggerType.CHARGING_STATE -> true
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("cancel".zuneCased(), color = palette.secondaryText)
                    }
                    Button(
                        onClick = {
                            val rule = TriggerRuleEntity(
                                id = existingRule?.id ?: 0L,
                                profileId = profileId,
                                type = selectedType,
                                isEnabled = true,
                                wifiSsid = if (selectedType == TriggerType.WIFI_SSID) wifiSsid.trim() else null,
                                startMinuteOfDay = if (selectedType == TriggerType.TIME_SCHEDULE) {
                                    startHour * 60 + startMinute
                                } else null,
                                endMinuteOfDay = if (selectedType == TriggerType.TIME_SCHEDULE) {
                                    endHour * 60 + endMinute
                                } else null,
                                daysOfWeekMask = daysMask,
                                btDeviceAddress = if (selectedType == TriggerType.BLUETOOTH_DEVICE) btAddress else null,
                                btDeviceName = if (selectedType == TriggerType.BLUETOOTH_DEVICE) btName.trim() else null,
                                chargingMode = if (selectedType == TriggerType.CHARGING_STATE) chargingMode else null
                            )
                            onSaveRule(rule)
                            onDismiss()
                        },
                        enabled = isSaveValid,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                    ) {
                        Text("save trigger".zuneCased())
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    val palette = ZuneTheme.palette
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label.zuneCased(),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.secondaryText
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = { onHourChange(hour - 1) }) { Text("-1h") }
            Text(
                text = String.format(java.util.Locale.US, "%02d:%02d", hour, minute),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )
            OutlinedButton(onClick = { onHourChange(hour + 1) }) { Text("+1h") }
            OutlinedButton(onClick = { onMinuteChange(minute + 15) }) { Text("+15m") }
        }
    }
}

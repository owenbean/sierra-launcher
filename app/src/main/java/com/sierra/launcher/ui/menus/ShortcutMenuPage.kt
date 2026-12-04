package com.sierra.launcher.ui.menus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.prefs.LauncherPrefsState
import com.sierra.launcher.data.prefs.WeatherLocationMode
import com.sierra.launcher.data.weather.WeatherDisplayState
import com.sierra.launcher.domain.context.ContextSnapshot
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.ui.components.ZunePivotHeader
import com.sierra.launcher.ui.components.ZuneWeatherIcon
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CLOCK_FORMAT_12H = DateTimeFormatter.ofPattern("hh:mm", Locale.US)
private val DATE_LINE_FORMAT = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShortcutMenuPage(
    resolvedSlot: ResolvedMenuSlot,
    nextMenuTitle: String?,
    swipeOffsetFraction: Float,
    isSleepMinimalOled: Boolean,
    activeBadgeText: String,
    contextSnapshot: ContextSnapshot,
    prefs: LauncherPrefsState,
    weather: WeatherDisplayState?,
    onTapClock: () -> Unit,
    onTapWeather: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onTapNextPivot: () -> Unit,
    onLaunchShortcut: (MenuShortcutEntity) -> Unit,
    onLongPressShortcut: (MenuShortcutEntity) -> Unit,
    onOpenMenuQuickEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current
    val isPrimary = resolvedSlot.slot.isPrimaryLanding

    Box(
        modifier = modifier
            .fillMaxSize()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenMenuQuickEdit()
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 26.dp)
        ) {
            if (isPrimary) {
                Spacer(modifier = Modifier.height(24.dp))
                PrimaryHomeHeader(
                    contextSnapshot = contextSnapshot,
                    prefs = prefs,
                    weather = weather,
                    isSleepMinimalOled = isSleepMinimalOled,
                    activeBadgeText = activeBadgeText,
                    onTapClock = onTapClock,
                    onTapWeather = onTapWeather,
                    onOpenProfileSwitcher = onOpenProfileSwitcher
                )
                Spacer(modifier = Modifier.height(if (isSleepMinimalOled) 44.dp else 28.dp))
            } else {
                Spacer(modifier = Modifier.height(32.dp))
            }

            // In Sleep minimal OLED mode on the Primary Landing menu, suppress pivot header chrome completely
            val showPivotHeader = !(isPrimary && isSleepMinimalOled)
            if (showPivotHeader) {
                ZunePivotHeader(
                    currentTitle = resolvedSlot.menu.title,
                    nextTitle = nextMenuTitle,
                    swipeOffsetFraction = swipeOffsetFraction,
                    onTapNextTitle = onTapNextPivot,
                    onLongPressHeader = onOpenMenuQuickEdit
                )
                Spacer(modifier = Modifier.height(22.dp))
            }

            if (resolvedSlot.shortcuts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp)
                        .combinedClickable(
                            onClick = onOpenMenuQuickEdit,
                            onLongClick = onOpenMenuQuickEdit
                        )
                ) {
                    Text(
                        text = "+ add shortcuts to ${resolvedSlot.menu.title}".zuneCased(),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.secondaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = resolvedSlot.shortcuts,
                        key = { _, item -> item.id }
                    ) { index, shortcut ->
                        ZuneShortcutRow(
                            shortcut = shortcut,
                            isFirstItem = index == 0 && !palette.isMinimalOled,
                            onTap = { onLaunchShortcut(shortcut) },
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressShortcut(shortcut)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrimaryHomeHeader(
    contextSnapshot: ContextSnapshot,
    prefs: LauncherPrefsState,
    weather: WeatherDisplayState?,
    isSleepMinimalOled: Boolean,
    activeBadgeText: String,
    onTapClock: () -> Unit,
    onTapWeather: () -> Unit,
    onOpenProfileSwitcher: () -> Unit
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current

    val clockText = remember(contextSnapshot.currentTime.hour, contextSnapshot.currentTime.minute) {
        contextSnapshot.currentTime.format(CLOCK_FORMAT_12H)
    }

    val dateBatteryText = remember(
        contextSnapshot.currentTime.dayOfYear,
        contextSnapshot.batteryPercent,
        contextSnapshot.chargingState
    ) {
        val dateStr = contextSnapshot.currentTime.format(DATE_LINE_FORMAT)
        val chargingSuffix = if (contextSnapshot.chargingState.isCharging) " · charging" else ""
        "$dateStr · ${contextSnapshot.batteryPercent}%$chargingSuffix"
    }

    val triggerLongPressProfileSwitcher = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onOpenProfileSwitcher()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Large thin-weight clock: Tap -> Clock/Alarms; Long-press -> Quick Profile Switcher
        Text(
            text = clockText,
            style = MaterialTheme.typography.displayLarge,
            color = palette.primaryText,
            modifier = Modifier.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapClock,
                onLongClick = triggerLongPressProfileSwitcher
            )
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Date & Battery row: Long-press -> Quick Profile Switcher
        Text(
            text = dateBatteryText.zuneCased(),
            style = MaterialTheme.typography.bodyLarge,
            color = palette.secondaryText,
            modifier = Modifier.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = triggerLongPressProfileSwitcher
            )
        )

        // Weather Indicator Row (shown directly beneath Date & Battery)
        val shouldShowWeather = prefs.showWeatherOnHome &&
            !(isSleepMinimalOled && !prefs.showWeatherInSleepMode)

        if (shouldShowWeather) {
            Spacer(modifier = Modifier.height(8.dp))
            WeatherHeaderRow(
                weather = weather,
                isConfigured = prefs.weatherLocationMode != WeatherLocationMode.UNCONFIGURED,
                isSleepMinimalOled = isSleepMinimalOled,
                onTap = onTapWeather,
                onLongPress = triggerLongPressProfileSwitcher
            )
        }

        // Active-Profile Indicator Pill (HIDDEN by default; visible only when toggled ON in Settings)
        if (prefs.showActiveProfileBadge) {
            Spacer(modifier = Modifier.height(12.dp))
            ActiveProfilePillBadge(
                badgeText = activeBadgeText,
                isSleepMinimalOled = isSleepMinimalOled,
                onClick = onOpenProfileSwitcher,
                onLongClick = triggerLongPressProfileSwitcher
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeatherHeaderRow(
    weather: WeatherDisplayState?,
    isConfigured: Boolean,
    isSleepMinimalOled: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = ZuneTheme.palette
    val iconTint = if (isSleepMinimalOled || palette.isMinimalOled) {
        Color.White
    } else {
        palette.primaryAccent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .padding(vertical = 2.dp)
    ) {
        if (weather != null) {
            ZuneWeatherIcon(
                condition = weather.dailyCondition,
                tint = iconTint,
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            val weatherLine = "${weather.currentTemp}°  ·  h ${weather.highTemp}°  l ${weather.lowTemp}°"
            Text(
                text = weatherLine.zuneCased(),
                style = MaterialTheme.typography.bodyLarge,
                color = palette.primaryText.copy(alpha = 0.92f)
            )
        } else {
            val prompt = if (isConfigured) "updating weather..." else "set weather"
            Text(
                text = prompt.zuneCased(),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveProfilePillBadge(
    badgeText: String,
    isSleepMinimalOled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = ZuneTheme.palette
    val containerColor = if (isSleepMinimalOled) {
        Color.Transparent
    } else {
        palette.cardSurface.copy(alpha = 0.85f)
    }
    val border = BorderStroke(
        width = 1.dp,
        color = if (isSleepMinimalOled) palette.borderHairline else palette.primaryAccent.copy(alpha = 0.38f)
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = border,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isSleepMinimalOled) Color.White else palette.primaryAccent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${badgeText.zuneCased()} ▾",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSleepMinimalOled) palette.secondaryText else palette.primaryAccent
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZuneShortcutRow(
    shortcut: MenuShortcutEntity,
    isFirstItem: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = ZuneTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress
            )
            .padding(vertical = 4.dp)
    ) {
        if (isPressed || isFirstItem) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (isPressed) palette.secondaryAccent else palette.primaryAccent
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Text(
            text = shortcut.customLabel.zuneCased(),
            style = MaterialTheme.typography.titleLarge,
            color = if (isPressed) palette.primaryAccent else palette.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

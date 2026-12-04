package com.sierra.launcher.ui.menus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.apps.InstalledAppsRepository
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import kotlinx.coroutines.launch

private data class AppGroupSection(
    val sectionChar: Char,
    val apps: List<InstalledApp>
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllAppsMenuPage(
    menuTitle: String,
    installedApps: List<InstalledApp>,
    onLaunchApp: (InstalledApp) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMenuQuickEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filteredApps = remember(installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            installedApps
        } else {
            installedApps.filter { app ->
                app.sortKey.contains(q) || app.packageName.lowercase().contains(q)
            }
        }
    }

    val groupedSections = remember(filteredApps) {
        filteredApps
            .groupBy { it.sectionKey }
            .entries
            .sortedBy { (ch, _) -> if (ch == '#') 0 else ch.code }
            .map { (ch, list) -> AppGroupSection(ch, list) }
    }

    // Precompute sectionChar -> flat LazyColumn item index for instant A-Z jumping
    val sectionToFlatIndex = remember(groupedSections) {
        val map = HashMap<Char, Int>()
        var runningIndex = 0
        for (section in groupedSections) {
            map[section.sectionChar] = runningIndex
            runningIndex += section.apps.size
        }
        map
    }

    val activeVisibleSection by remember(groupedSections) {
        derivedStateOf {
            val firstIdx = listState.firstVisibleItemIndex
            var cursor = 0
            var found = groupedSections.firstOrNull()?.sectionChar ?: 'a'
            for (section in groupedSections) {
                if (firstIdx >= cursor) {
                    found = section.sectionChar
                }
                cursor += section.apps.size
            }
            found
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 8.dp)
    ) {
        Spacer(modifier = Modifier.height(26.dp))

        // Top Header: Bold "all apps" on left + quick "settings" button on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = menuTitle.zuneCased(),
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primaryText,
                modifier = Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenMenuQuickEdit()
                    }
                )
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        onClick = onOpenSettings,
                        onLongClick = onOpenMenuQuickEdit
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "settings".zuneCased(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.secondaryText
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cardSurface.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, palette.borderHairline),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = palette.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Instant Search Bar (Zune flat dark field with bottom accent bar)
        ZuneSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onClear = {
                searchQuery = ""
                focusManager.clearFocus()
            },
            onSubmitTopResult = {
                filteredApps.firstOrNull()?.let { top ->
                    focusManager.clearFocus()
                    onLaunchApp(top)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 16.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Main Body: App List + Right-edge A-Z Jump Rail
        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                groupedSections.forEach { section ->
                    items(
                        items = section.apps,
                        key = { "${it.packageName}:${it.activityName}:${it.userSerialNumber}" }
                    ) { app ->
                        val isFirstInGroup = section.apps.first() == app && searchQuery.isBlank()
                        ZuneAllAppsRow(
                            app = app,
                            leadingLetterSquare = if (isFirstInGroup) section.sectionChar else null,
                            isHighlightedGroup = section.sectionChar == activeVisibleSection,
                            onTap = {
                                focusManager.clearFocus()
                                onLaunchApp(app)
                            },
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressApp(app)
                            }
                        )
                    }
                }
            }

            if (searchQuery.isBlank()) {
                AlphabetJumpRail(
                    activeSection = activeVisibleSection,
                    availableSections = sectionToFlatIndex.keys,
                    onScrubToSection = { targetChar ->
                        val targetIdx = sectionToFlatIndex[targetChar]
                        if (targetIdx != null) {
                            coroutineScope.launch {
                                listState.scrollToItem(targetIdx)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ZuneSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmitTopResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZuneTheme.palette

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
            .background(palette.cardSurface.copy(alpha = 0.85f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = palette.secondaryText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "search apps...".zuneCased(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.secondaryText
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.primaryText),
                    cursorBrush = SolidColor(palette.primaryAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitTopResult() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(22.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = palette.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    if (palette.isMinimalOled) SolidColor(palette.borderHairline) else palette.accentBrush
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZuneAllAppsRow(
    app: InstalledApp,
    leadingLetterSquare: Char?,
    isHighlightedGroup: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = ZuneTheme.palette

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .padding(vertical = 4.dp)
    ) {
        if (leadingLetterSquare != null) {
            val borderBrush = if (isHighlightedGroup && !palette.isMinimalOled) {
                palette.accentBrush
            } else {
                SolidColor(palette.primaryAccent.copy(alpha = 0.72f))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .border(width = 1.5.dp, brush = borderBrush, shape = RoundedCornerShape(3.dp))
            ) {
                Text(
                    text = leadingLetterSquare.toString().zuneCased(),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (isHighlightedGroup) palette.secondaryAccent else palette.primaryAccent
                )
            }
        } else {
            Spacer(modifier = Modifier.width(30.dp))
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = app.label.zuneCased(),
            style = MaterialTheme.typography.titleMedium,
            color = palette.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AlphabetJumpRail(
    activeSection: Char,
    availableSections: Set<Char>,
    onScrubToSection: (Char) -> Unit
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current
    val letters = InstalledAppsRepository.INDEX_SECTIONS

    var railHeightPx by remember { mutableFloatStateOf(1f) }
    var lastScrubbedChar by remember { mutableStateOf<Char?>(null) }

    fun handleTouchAtY(y: Float) {
        if (railHeightPx <= 0f) return
        val index = ((y / railHeightPx) * letters.size)
            .toInt()
            .coerceIn(0, letters.lastIndex)
        val ch = letters[index]
        if (ch != lastScrubbedChar && availableSections.contains(ch)) {
            lastScrubbedChar = ch
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onScrubToSection(ch)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier
            .width(26.dp)
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .onSizeChanged { railHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(availableSections) {
                detectTapGestures { offset ->
                    lastScrubbedChar = null
                    handleTouchAtY(offset.y)
                }
            }
            .pointerInput(availableSections) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        lastScrubbedChar = null
                        handleTouchAtY(offset.y)
                    },
                    onDragEnd = { lastScrubbedChar = null },
                    onDragCancel = { lastScrubbedChar = null },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        handleTouchAtY(change.position.y)
                    }
                )
            }
    ) {
        letters.forEach { ch ->
            val isActive = ch == activeSection
            val hasItems = availableSections.contains(ch)
            Text(
                text = ch.toString().zuneCased(),
                fontSize = 11.sp,
                lineHeight = 12.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isActive -> palette.primaryAccent
                    hasItems -> palette.secondaryText
                    else -> palette.dimmedPivotText.copy(alpha = 0.55f)
                },
                textAlign = TextAlign.Center
            )
        }
    }
}

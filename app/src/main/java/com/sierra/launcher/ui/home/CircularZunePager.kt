package com.sierra.launcher.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.sierra.launcher.data.apps.InstalledApp
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuShortcutEntity
import com.sierra.launcher.data.db.MenuType
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.domain.engine.LauncherDomainState
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.ui.menus.AllAppsMenuPage
import com.sierra.launcher.ui.menus.ShortcutMenuPage
import com.sierra.launcher.ui.menus.WidgetMenuPage
import com.sierra.launcher.ui.wallpaper.WallpaperBackdropLayer
import com.sierra.launcher.ui.widget.CandidateWidgetProvider
import com.sierra.launcher.ui.widget.SierraAppWidgetHost
import kotlinx.coroutines.launch

private const val CIRCULAR_VIRTUAL_PAGE_COUNT = 10_000
private const val CIRCULAR_MIDPOINT_BASE = 5_000

@Composable
fun CircularZunePager(
    domainState: LauncherDomainState,
    installedApps: List<InstalledApp>,
    widgetHost: SierraAppWidgetHost,
    homeResetNonce: Int,
    onSystemWallpaperRequiredChange: (Boolean) -> Unit,
    onTapClock: () -> Unit,
    onTapWeather: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onLaunchShortcut: (MenuShortcutEntity) -> Unit,
    onLongPressShortcut: (ResolvedMenuSlot, MenuShortcutEntity) -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit,
    onRequestBindWidget: (MenuEntity, CandidateWidgetProvider?) -> Unit,
    onOpenWidgetPicker: (MenuEntity) -> Unit,
    onOpenMenuQuickEdit: (ResolvedMenuSlot) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val menus = domainState.activeMenus
    if (menus.isEmpty()) return

    val menuCount = menus.size
    val primaryIdx = domainState.primaryLandingIndex.coerceIn(0, menuCount - 1)
    val useCircularWrap = domainState.prefs.wrapAroundPivots && menuCount > 1

    val initialVirtualPage = rememberInitialPage(
        useCircularWrap = useCircularWrap,
        menuCount = menuCount,
        primaryIdx = primaryIdx
    )

    val pagerState = rememberPagerState(
        initialPage = initialVirtualPage,
        pageCount = { if (useCircularWrap) CIRCULAR_VIRTUAL_PAGE_COUNT else menuCount }
    )
    val coroutineScope = rememberCoroutineScope()

    // Snap cleanly to Primary Landing Menu whenever active profile changes or circular mode toggles
    val activeProfileId = domainState.activeProfile?.id
    LaunchedEffect(activeProfileId, useCircularWrap, menuCount, primaryIdx) {
        val target = computeNearestPageForIndex(
            currentPage = pagerState.currentPage,
            targetRealIndex = primaryIdx,
            menuCount = menuCount,
            useCircularWrap = useCircularWrap
        )
        if (pagerState.currentPage != target) {
            pagerState.scrollToPage(target)
        }
    }

    // Smoothly return to Primary Landing Menu when user presses system Home gesture/button
    LaunchedEffect(homeResetNonce) {
        if (homeResetNonce > 0) {
            val target = computeNearestPageForIndex(
                currentPage = pagerState.currentPage,
                targetRealIndex = primaryIdx,
                menuCount = menuCount,
                useCircularWrap = useCircularWrap
            )
            if (pagerState.currentPage != target) {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // On a Launcher, Back button from a secondary menu returns to Primary Home; on Primary Home, Back is a no-op!
    val currentRealIndex = pagerState.currentPage.mod(menuCount)
    BackHandler(enabled = true) {
        if (currentRealIndex != primaryIdx) {
            val target = computeNearestPageForIndex(
                currentPage = pagerState.currentPage,
                targetRealIndex = primaryIdx,
                menuCount = menuCount,
                useCircularWrap = useCircularWrap
            )
            coroutineScope.launch {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    val isSleepMinimalOled = domainState.activeProfile?.let {
        it.themePreset == ThemePreset.OLED_BW && it.forcePureOledBlack
    } ?: false

    Box(modifier = modifier.fillMaxSize()) {
        WallpaperBackdropLayer(
            menus = menus,
            pagerState = pagerState,
            onSystemWallpaperRequiredChange = onSystemWallpaperRequiredChange,
            modifier = Modifier.fillMaxSize()
        )

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            key = { virtualPage ->
                val realIdx = virtualPage.mod(menuCount)
                "${menus[realIdx].menu.id}_$virtualPage"
            },
            modifier = Modifier.fillMaxSize()
        ) { virtualPage ->
            val realIndex = virtualPage.mod(menuCount)
            val resolvedSlot = menus[realIndex]
            val nextTitle = if (menuCount > 1) {
                val nextIndex = if (useCircularWrap) {
                    (realIndex + 1) % menuCount
                } else {
                    (realIndex + 1).takeIf { it < menuCount }
                }
                nextIndex?.let { menus[it].menu.title }
            } else {
                null
            }

            val pageOffset = (pagerState.currentPage - virtualPage) + pagerState.currentPageOffsetFraction

            when (resolvedSlot.menu.type) {
                MenuType.SHORTCUT_LIST -> {
                    ShortcutMenuPage(
                        resolvedSlot = resolvedSlot,
                        nextMenuTitle = nextTitle,
                        swipeOffsetFraction = pageOffset,
                        isSleepMinimalOled = isSleepMinimalOled,
                        activeBadgeText = domainState.activeBadgeText,
                        contextSnapshot = domainState.contextSnapshot,
                        prefs = domainState.prefs,
                        weather = domainState.weather,
                        onTapClock = onTapClock,
                        onTapWeather = onTapWeather,
                        onOpenProfileSwitcher = onOpenProfileSwitcher,
                        onTapNextPivot = {
                            val nextPage = virtualPage + 1
                            if (nextPage < pagerState.pageCount) {
                                coroutineScope.launch { pagerState.animateScrollToPage(nextPage) }
                            }
                        },
                        onLaunchShortcut = onLaunchShortcut,
                        onLongPressShortcut = { sc -> onLongPressShortcut(resolvedSlot, sc) },
                        onOpenMenuQuickEdit = { onOpenMenuQuickEdit(resolvedSlot) }
                    )
                }

                MenuType.WIDGET_PAGE -> {
                    WidgetMenuPage(
                        resolvedSlot = resolvedSlot,
                        nextMenuTitle = nextTitle,
                        swipeOffsetFraction = pageOffset,
                        isActiveVirtualPage = virtualPage == pagerState.currentPage,
                        widgetHost = widgetHost,
                        onTapNextPivot = {
                            val nextPage = virtualPage + 1
                            if (nextPage < pagerState.pageCount) {
                                coroutineScope.launch { pagerState.animateScrollToPage(nextPage) }
                            }
                        },
                        onRequestBindWidget = onRequestBindWidget,
                        onOpenWidgetPicker = onOpenWidgetPicker,
                        onOpenMenuQuickEdit = { onOpenMenuQuickEdit(resolvedSlot) }
                    )
                }

                MenuType.ALL_APPS -> {
                    AllAppsMenuPage(
                        menuTitle = resolvedSlot.menu.title,
                        installedApps = installedApps,
                        onLaunchApp = onLaunchApp,
                        onLongPressApp = onLongPressApp,
                        onOpenSettings = onOpenSettings,
                        onOpenMenuQuickEdit = { onOpenMenuQuickEdit(resolvedSlot) }
                    )
                }
            }
        }
    }
}

private fun rememberInitialPage(
    useCircularWrap: Boolean,
    menuCount: Int,
    primaryIdx: Int
): Int {
    if (!useCircularWrap || menuCount <= 1) return primaryIdx
    val alignedBase = CIRCULAR_MIDPOINT_BASE - (CIRCULAR_MIDPOINT_BASE % menuCount)
    return alignedBase + primaryIdx
}

private fun computeNearestPageForIndex(
    currentPage: Int,
    targetRealIndex: Int,
    menuCount: Int,
    useCircularWrap: Boolean
): Int {
    if (!useCircularWrap || menuCount <= 1) return targetRealIndex
    // Recenter around midpoint if user drifted near virtual boundaries
    if (currentPage < 500 || currentPage > CIRCULAR_VIRTUAL_PAGE_COUNT - 500) {
        val alignedBase = CIRCULAR_MIDPOINT_BASE - (CIRCULAR_MIDPOINT_BASE % menuCount)
        return alignedBase + targetRealIndex
    }
    val currentReal = currentPage.mod(menuCount)
    var delta = targetRealIndex - currentReal
    if (delta > menuCount / 2) delta -= menuCount
    if (delta < -menuCount / 2) delta += menuCount
    return currentPage + delta
}

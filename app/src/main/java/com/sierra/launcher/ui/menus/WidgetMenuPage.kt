package com.sierra.launcher.ui.menus

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.sierra.launcher.data.db.MenuEntity
import com.sierra.launcher.data.db.MenuIds
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.ui.components.ZunePivotHeader
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased
import com.sierra.launcher.ui.widget.CandidateWidgetProvider
import com.sierra.launcher.ui.widget.SierraAppWidgetHost

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetMenuPage(
    resolvedSlot: ResolvedMenuSlot,
    nextMenuTitle: String?,
    swipeOffsetFraction: Float,
    isActiveVirtualPage: Boolean,
    widgetHost: SierraAppWidgetHost,
    onTapNextPivot: () -> Unit,
    onRequestBindWidget: (MenuEntity, CandidateWidgetProvider?) -> Unit,
    onOpenWidgetPicker: (MenuEntity) -> Unit,
    onOpenMenuQuickEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current
    val menu = resolvedSlot.menu
    val isCalendarDefault = menu.id == MenuIds.CALENDAR ||
        menu.title.equals("calendar", ignoreCase = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 26.dp)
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
        Spacer(modifier = Modifier.height(32.dp))

        ZunePivotHeader(
            currentTitle = menu.title,
            nextTitle = nextMenuTitle,
            swipeOffsetFraction = swipeOffsetFraction,
            onTapNextTitle = onTapNextPivot,
            onLongPressHeader = onOpenMenuQuickEdit
        )

        Spacer(modifier = Modifier.height(20.dp))

        val boundWidgetId = menu.appWidgetId
        val providerInfo = remember(boundWidgetId, menu.widgetProvider) {
            boundWidgetId?.let { id ->
                runCatching { widgetHost.appWidgetManager.getAppWidgetInfo(id) }.getOrNull()
            }
        }

        if (boundWidgetId != null && providerInfo != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 16.dp)
            ) {
                val widthDp = maxWidth.value
                val heightDp = maxHeight.value

                // Single-parent virtual-page guard for circular wrap-around pager
                if (isActiveVirtualPage) {
                    HostedAppWidgetContainer(
                        widgetHost = widgetHost,
                        appWidgetId = boundWidgetId,
                        widthDp = widthDp,
                        heightDp = heightDp
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        } else {
            val candidates = remember(isCalendarDefault) {
                widgetHost.getAvailableProviders(prioritizeCalendar = isCalendarDefault)
            }
            val googleCalendarCandidate = candidates.firstOrNull { it.isGoogleCalendar }
                ?: candidates.firstOrNull { it.isCalendarRelated }

            WidgetUnboundSetupCard(
                menu = menu,
                preferredCalendarCandidate = if (isCalendarDefault) googleCalendarCandidate else null,
                onBindPreferred = { candidate -> onRequestBindWidget(menu, candidate) },
                onChooseAnyWidget = { onOpenWidgetPicker(menu) }
            )
        }
    }
}

@Composable
private fun HostedAppWidgetContainer(
    widgetHost: SierraAppWidgetHost,
    appWidgetId: Int,
    widthDp: Float,
    heightDp: Float
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val providerInfo = remember(appWidgetId) {
        widgetHost.appWidgetManager.getAppWidgetInfo(appWidgetId)
    }

    val widgetView = remember(appWidgetId, providerInfo) {
        if (providerInfo != null) {
            widgetHost.createView(context, appWidgetId, providerInfo).apply {
                setAppWidget(appWidgetId, providerInfo)
            }
        } else {
            null
        }
    }

    if (widgetView != null) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    (widgetView.parent as? ViewGroup)?.removeView(widgetView)
                    addView(
                        widgetView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            update = { container ->
                if (widgetView.parent !== container) {
                    (widgetView.parent as? ViewGroup)?.removeView(widgetView)
                    container.removeAllViews()
                    container.addView(
                        widgetView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
                val w = widthDp.coerceAtLeast(180f)
                val h = heightDp.coerceAtLeast(220f)
                runCatching {
                    widgetView.updateAppWidgetSize(
                        Bundle(),
                        listOf(SizeF(w, h))
                    )
                }.onFailure {
                    val opts = Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h.toInt())
                    }
                    widgetHost.appWidgetManager.updateAppWidgetOptions(appWidgetId, opts)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun WidgetUnboundSetupCard(
    menu: MenuEntity,
    preferredCalendarCandidate: CandidateWidgetProvider?,
    onBindPreferred: (CandidateWidgetProvider) -> Unit,
    onChooseAnyWidget: () -> Unit
) {
    val palette = ZuneTheme.palette

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.cardSurface.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, palette.borderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "${menu.title} widget".zuneCased(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.primaryText
            )

            Text(
                text = if (preferredCalendarCandidate != null) {
                    "connect ${preferredCalendarCandidate.appLabel} (${preferredCalendarCandidate.widgetLabel}) or pick any installed widget."
                        .zuneCased()
                } else {
                    "select an installed android widget to display on this pivot menu.".zuneCased()
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )

            if (preferredCalendarCandidate != null) {
                OutlinedButton(
                    onClick = { onBindPreferred(preferredCalendarCandidate) },
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primaryAccent)
                ) {
                    Text(
                        text = "connect ${preferredCalendarCandidate.widgetLabel}".zuneCased()
                    )
                }
            }

            OutlinedButton(
                onClick = onChooseAnyWidget,
                border = BorderStroke(1.dp, palette.borderHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primaryText)
            ) {
                Text(text = "choose widget...".zuneCased())
            }
        }
    }
}

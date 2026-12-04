package com.sierra.launcher.ui.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

data class CandidateWidgetProvider(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String,
    val isGoogleCalendar: Boolean,
    val isCalendarRelated: Boolean
)

/**
 * Custom AppWidgetHostView that disambiguates vertical scrolling inside scrollable widgets
 * (such as Google Calendar's Schedule list) from horizontal Zune pivot paging.
 */
class SwipeFriendlyAppWidgetHostView(context: Context) : AppWidgetHostView(context) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var decidedAxis = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                decidedAxis = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!decidedAxis) {
                    val dx = abs(ev.x - downX)
                    val dy = abs(ev.y - downY)
                    if (dy > touchSlop && dy > dx * 1.15f) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        decidedAxis = true
                    } else if (dx > touchSlop && dx > dy) {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        decidedAxis = true
                    }
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                decidedAxis = false
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

class SierraAppWidgetHost(context: Context) : AppWidgetHost(
    context.applicationContext,
    HOST_ID
) {
    private val appContext = context.applicationContext
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(appContext)

    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView {
        return SwipeFriendlyAppWidgetHostView(context)
    }

    fun getAvailableProviders(prioritizeCalendar: Boolean): List<CandidateWidgetProvider> {
        val pm = appContext.packageManager
        val providers = runCatching { appWidgetManager.installedProviders }.getOrDefault(emptyList())
        return providers.map { info ->
            val pkg = info.provider.packageName
            val appLabel = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            val widgetLabel = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty().ifBlank { appLabel }
            val isGCal = pkg == GOOGLE_CALENDAR_PACKAGE
            val isCal = isGCal ||
                pkg.contains("calendar", ignoreCase = true) ||
                widgetLabel.contains("calendar", ignoreCase = true) ||
                widgetLabel.contains("schedule", ignoreCase = true) ||
                widgetLabel.contains("agenda", ignoreCase = true)
            CandidateWidgetProvider(
                info = info,
                appLabel = appLabel,
                widgetLabel = widgetLabel,
                isGoogleCalendar = isGCal,
                isCalendarRelated = isCal
            )
        }.sortedWith(
            compareByDescending<CandidateWidgetProvider> { prioritizeCalendar && it.isGoogleCalendar }
                .thenByDescending { prioritizeCalendar && it.isCalendarRelated }
                .thenBy { it.appLabel.lowercase() }
                .thenBy { it.widgetLabel.lowercase() }
        )
    }

    companion object {
        const val HOST_ID = 2026
        const val GOOGLE_CALENDAR_PACKAGE = "com.google.android.calendar"
    }
}

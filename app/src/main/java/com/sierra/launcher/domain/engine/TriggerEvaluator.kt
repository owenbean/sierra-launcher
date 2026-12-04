package com.sierra.launcher.domain.engine

import com.sierra.launcher.data.db.ChargingMode
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileIds
import com.sierra.launcher.data.db.TriggerCombineMode
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.TriggerType
import com.sierra.launcher.domain.context.ActiveChargingState
import com.sierra.launcher.domain.context.ContextSnapshot
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TriggerMatchResult(
    val isMatch: Boolean,
    val matchedReasons: List<String>
)

data class ProfileResolutionOutcome(
    val activeProfile: ProfileEntity,
    val autoProfile: ProfileEntity,
    val isManualOverrideActive: Boolean,
    val shouldClearPersistedOverride: Boolean,
    val badgeText: String
)

object TriggerEvaluator {

    private val BADGE_TIME_FORMAT = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun evaluateProfile(
        profile: ProfileEntity,
        rules: List<TriggerRuleEntity>,
        context: ContextSnapshot
    ): TriggerMatchResult {
        if (!profile.isEnabled || profile.id == ProfileIds.DEFAULT) {
            return TriggerMatchResult(isMatch = false, matchedReasons = emptyList())
        }

        val enabledRules = rules.filter { it.isEnabled }
        if (enabledRules.isEmpty()) {
            return TriggerMatchResult(isMatch = false, matchedReasons = emptyList())
        }

        val evaluations = enabledRules.map { rule -> evaluateSingleRule(rule, context) }

        return when (profile.combineMode) {
            TriggerCombineMode.ANY -> {
                val reasons = evaluations.mapNotNull { it }
                TriggerMatchResult(isMatch = reasons.isNotEmpty(), matchedReasons = reasons)
            }

            TriggerCombineMode.ALL -> {
                val allMatched = evaluations.all { it != null }
                val reasons = if (allMatched) evaluations.filterNotNull() else emptyList()
                TriggerMatchResult(isMatch = allMatched, matchedReasons = reasons)
            }
        }
    }

    fun evaluateSingleRule(
        rule: TriggerRuleEntity,
        context: ContextSnapshot
    ): String? {
        if (!rule.isEnabled) return null
        return when (rule.type) {
            TriggerType.WIFI_SSID -> {
                val target = rule.wifiSsid?.trim()?.removeSurrounding("\"")
                val active = context.connectedWifiSsid?.trim()?.removeSurrounding("\"")
                if (!target.isNullOrBlank() && !active.isNullOrBlank() && target.equals(active, ignoreCase = true)) {
                    active.lowercase(Locale.ROOT)
                } else {
                    null
                }
            }

            TriggerType.TIME_SCHEDULE -> {
                val start = rule.startMinuteOfDay ?: return null
                val end = rule.endMinuteOfDay ?: return null
                if (isTimeInSchedule(context.currentTime, start, end, rule.daysOfWeekMask)) {
                    "until ${formatMinuteOfDay(end)}"
                } else {
                    null
                }
            }

            TriggerType.BLUETOOTH_DEVICE -> {
                val targetAddr = rule.btDeviceAddress?.trim()?.takeIf { it.isNotEmpty() }
                val targetName = rule.btDeviceName?.trim()?.takeIf { it.isNotEmpty() }
                val matchedDevice = context.connectedBluetoothDevices.firstOrNull { connected ->
                    val addrMatch = targetAddr != null &&
                        connected.address != null &&
                        targetAddr.equals(connected.address, ignoreCase = true)
                    val nameMatch = targetName != null &&
                        targetName.equals(connected.name, ignoreCase = true)
                    addrMatch || nameMatch
                }
                matchedDevice?.name?.lowercase(Locale.ROOT)
            }

            TriggerType.CHARGING_STATE -> {
                val mode = rule.chargingMode ?: ChargingMode.ANY_CHARGING
                val matches = when (mode) {
                    ChargingMode.ANY_CHARGING -> context.chargingState.isCharging
                    ChargingMode.AC_USB -> context.chargingState == ActiveChargingState.AC_USB
                    ChargingMode.WIRELESS -> context.chargingState == ActiveChargingState.WIRELESS
                    ChargingMode.UNPLUGGED -> context.chargingState == ActiveChargingState.DISCHARGING
                }
                if (matches) {
                    when (mode) {
                        ChargingMode.WIRELESS -> "wireless charging"
                        ChargingMode.UNPLUGGED -> "unplugged"
                        else -> "charging"
                    }
                } else {
                    null
                }
            }
        }
    }

    /**
     * Evaluates a schedule rule [startMinute, endMinute) against [dateTime] and 7-bit [daysMask]
     * (bit 0 = Monday .. bit 6 = Sunday).
     *
     * For overnight windows (startMinute > endMinute, e.g. 23:00 -> 06:30):
     * - Evening portion (now >= startMinute): checks TODAY's day bit.
     * - Post-midnight portion (now < endMinute): checks YESTERDAY's day bit so a Friday 11:00 PM
     *   overnight window stays active until Saturday 6:30 AM.
     */
    fun isTimeInSchedule(
        dateTime: LocalDateTime,
        startMinute: Int,
        endMinute: Int,
        daysMask: Int
    ): Boolean {
        if (daysMask == 0) return false
        val nowMinute = dateTime.hour * 60 + dateTime.minute

        return if (startMinute == endMinute) {
            // Full 24h on selected days
            isDayEnabled(dateTime.dayOfWeek, daysMask)
        } else if (startMinute < endMinute) {
            nowMinute in startMinute until endMinute &&
                isDayEnabled(dateTime.dayOfWeek, daysMask)
        } else {
            // Overnight wrap-around
            if (nowMinute >= startMinute) {
                isDayEnabled(dateTime.dayOfWeek, daysMask)
            } else if (nowMinute < endMinute) {
                val yesterday = dateTime.minusDays(1).dayOfWeek
                isDayEnabled(yesterday, daysMask)
            } else {
                false
            }
        }
    }

    fun isDayEnabled(dayOfWeek: DayOfWeek, daysMask: Int): Boolean {
        val bitIndex = dayOfWeek.value - 1 // MONDAY = 0 .. SUNDAY = 6
        return (daysMask and (1 shl bitIndex)) != 0
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val normalized = ((minuteOfDay % 1440) + 1440) % 1440
        val time = LocalTime.of(normalized / 60, normalized % 60)
        return time.format(BADGE_TIME_FORMAT).lowercase(Locale.ROOT)
    }

    fun summarizeRule(rule: TriggerRuleEntity): String {
        return when (rule.type) {
            TriggerType.WIFI_SSID -> "wi-fi: ${rule.wifiSsid ?: "unset"}"
            TriggerType.TIME_SCHEDULE -> {
                val start = formatMinuteOfDay(rule.startMinuteOfDay ?: 0)
                val end = formatMinuteOfDay(rule.endMinuteOfDay ?: 0)
                val days = summarizeDaysMask(rule.daysOfWeekMask)
                "$start – $end ($days)"
            }
            TriggerType.BLUETOOTH_DEVICE -> "bluetooth: ${rule.btDeviceName ?: rule.btDeviceAddress ?: "unset"}"
            TriggerType.CHARGING_STATE -> (rule.chargingMode ?: ChargingMode.ANY_CHARGING).displayName.lowercase(Locale.ROOT)
        }
    }

    fun summarizeDaysMask(mask: Int): String {
        return when (mask and TriggerRuleEntity.ALL_DAYS_MASK) {
            TriggerRuleEntity.ALL_DAYS_MASK -> "every day"
            TriggerRuleEntity.WEEKDAYS_MASK -> "weekdays"
            TriggerRuleEntity.WEEKENDS_MASK -> "weekends"
            0 -> "no days"
            else -> {
                val labels = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
                labels.filterIndexed { idx, _ -> (mask and (1 shl idx)) != 0 }.joinToString(", ")
            }
        }
    }

    /**
     * Resolves both the automatic winning profile (by priorityRank) and the effective active profile
     * accounting for any active manual override and the automatic override-clear FSM.
     */
    fun resolveEffectiveProfile(
        orderedProfiles: List<ProfileEntity>,
        triggersByProfileId: Map<String, List<TriggerRuleEntity>>,
        context: ContextSnapshot,
        manualOverrideProfileId: String?,
        baselineAutoProfileId: String?
    ): ProfileResolutionOutcome {
        val fallbackDefault = orderedProfiles.firstOrNull { it.id == ProfileIds.DEFAULT }
            ?: orderedProfiles.last()

        val sortedCandidates = orderedProfiles
            .filter { it.id != ProfileIds.DEFAULT }
            .sortedBy { it.priorityRank }

        var autoWinner: ProfileEntity = fallbackDefault
        var autoReasons: List<String> = emptyList()

        for (candidate in sortedCandidates) {
            val rules = triggersByProfileId[candidate.id].orEmpty()
            val eval = evaluateProfile(candidate, rules, context)
            if (eval.isMatch) {
                autoWinner = candidate
                autoReasons = eval.matchedReasons
                break
            }
        }

        // Check manual override FSM
        if (manualOverrideProfileId != null) {
            val overrideTarget = orderedProfiles.firstOrNull { it.id == manualOverrideProfileId }
            val autoChangedSinceOverride = baselineAutoProfileId != null &&
                autoWinner.id != baselineAutoProfileId

            if (overrideTarget == null || autoChangedSinceOverride) {
                // Automatic trigger state changed (or overridden profile was deleted) -> auto-clear override!
                return ProfileResolutionOutcome(
                    activeProfile = autoWinner,
                    autoProfile = autoWinner,
                    isManualOverrideActive = false,
                    shouldClearPersistedOverride = true,
                    badgeText = formatBadge(autoWinner.name, autoReasons, isManual = false)
                )
            } else {
                return ProfileResolutionOutcome(
                    activeProfile = overrideTarget,
                    autoProfile = autoWinner,
                    isManualOverrideActive = true,
                    shouldClearPersistedOverride = false,
                    badgeText = formatBadge(overrideTarget.name, emptyList(), isManual = true)
                )
            }
        }

        return ProfileResolutionOutcome(
            activeProfile = autoWinner,
            autoProfile = autoWinner,
            isManualOverrideActive = false,
            shouldClearPersistedOverride = false,
            badgeText = formatBadge(autoWinner.name, autoReasons, isManual = false)
        )
    }

    private fun formatBadge(
        profileName: String,
        reasons: List<String>,
        isManual: Boolean
    ): String {
        val base = profileName.trim().lowercase(Locale.ROOT)
        return when {
            isManual -> "$base · manual"
            reasons.isNotEmpty() -> "$base · ${reasons.take(2).joinToString(" + ")}"
            else -> base
        }
    }
}

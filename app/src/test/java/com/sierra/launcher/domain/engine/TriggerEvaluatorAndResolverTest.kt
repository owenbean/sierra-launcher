package com.sierra.launcher.domain.engine

import com.sierra.launcher.data.db.ChargingMode
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.ProfileIds
import com.sierra.launcher.data.db.ThemePreset
import com.sierra.launcher.data.db.TriggerCombineMode
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.data.db.TriggerType
import com.sierra.launcher.domain.context.ActiveChargingState
import com.sierra.launcher.domain.context.BtDeviceIdentifier
import com.sierra.launcher.domain.context.ContextSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TriggerEvaluatorAndResolverTest {

    private val sleepProfile = ProfileEntity(
        id = ProfileIds.SLEEP,
        name = "Sleep",
        themePreset = ThemePreset.OLED_BW,
        priorityRank = 0,
        isBuiltIn = true,
        forcePureOledBlack = true
    )
    private val workProfile = ProfileEntity(
        id = ProfileIds.WORK,
        name = "Work",
        themePreset = ThemePreset.TEAL_CYAN,
        priorityRank = 1,
        isBuiltIn = true
    )
    private val defaultProfile = ProfileEntity(
        id = ProfileIds.DEFAULT,
        name = "Default",
        themePreset = ThemePreset.ZUNE_MAGENTA_ORANGE,
        priorityRank = ProfileIds.DEFAULT_PRIORITY_RANK,
        isBuiltIn = true
    )

    private val allProfiles = listOf(sleepProfile, workProfile, defaultProfile)

    @Test
    fun `overnight schedule matches across midnight and respects start-day mask`() {
        // Weekdays only (Mon..Fri = bits 0..4 = 0b0011111)
        val start23 = 23 * 60
        val end0630 = 6 * 60 + 30
        val weekdaysMask = TriggerRuleEntity.WEEKDAYS_MASK

        // Friday 2026-12-04 at 23:30 -> matches Friday night
        val friLate = LocalDateTime.of(2026, 12, 4, 23, 30)
        assertTrue(TriggerEvaluator.isTimeInSchedule(friLate, start23, end0630, weekdaysMask))

        // Saturday 2026-12-05 at 02:15 -> post-midnight continuation of Friday night -> matches!
        val satEarlyMorning = LocalDateTime.of(2026, 12, 5, 2, 15)
        assertTrue(TriggerEvaluator.isTimeInSchedule(satEarlyMorning, start23, end0630, weekdaysMask))

        // Saturday 2026-12-05 at 06:30 -> window ended -> false
        val satAtEnd = LocalDateTime.of(2026, 12, 5, 6, 30)
        assertFalse(TriggerEvaluator.isTimeInSchedule(satAtEnd, start23, end0630, weekdaysMask))

        // Saturday 2026-12-05 at 23:30 -> Saturday not in weekdaysMask -> false
        val satNight = LocalDateTime.of(2026, 12, 5, 23, 30)
        assertFalse(TriggerEvaluator.isTimeInSchedule(satNight, start23, end0630, weekdaysMask))

        // Sunday 2026-12-06 at 01:30 -> continuation of Saturday night -> false
        val sunEarlyMorning = LocalDateTime.of(2026, 12, 6, 1, 30)
        assertFalse(TriggerEvaluator.isTimeInSchedule(sunEarlyMorning, start23, end0630, weekdaysMask))
    }

    @Test
    fun `combineMode ALL requires every enabled rule while ANY matches single rule`() {
        val commuteProfile = ProfileEntity(
            id = "commute",
            name = "Commute",
            themePreset = ThemePreset.AMBER_GOLD,
            priorityRank = 2,
            combineMode = TriggerCombineMode.ALL
        )
        val btRule = TriggerRuleEntity(
            id = 1,
            profileId = "commute",
            type = TriggerType.BLUETOOTH_DEVICE,
            btDeviceName = "Car Audio"
        )
        val chargingRule = TriggerRuleEntity(
            id = 2,
            profileId = "commute",
            type = TriggerType.CHARGING_STATE,
            chargingMode = ChargingMode.AC_USB
        )

        val onlyBtConnected = ContextSnapshot(
            connectedBluetoothDevices = setOf(BtDeviceIdentifier("AA:BB:CC", "Car Audio")),
            chargingState = ActiveChargingState.DISCHARGING
        )
        assertFalse(
            TriggerEvaluator.evaluateProfile(commuteProfile, listOf(btRule, chargingRule), onlyBtConnected).isMatch
        )

        val bothBtAndCharging = onlyBtConnected.copy(chargingState = ActiveChargingState.AC_USB)
        val allEval = TriggerEvaluator.evaluateProfile(commuteProfile, listOf(btRule, chargingRule), bothBtAndCharging)
        assertTrue(allEval.isMatch)
        assertEquals(2, allEval.matchedReasons.size)

        val anyModeProfile = commuteProfile.copy(combineMode = TriggerCombineMode.ANY)
        assertTrue(
            TriggerEvaluator.evaluateProfile(anyModeProfile, listOf(btRule, chargingRule), onlyBtConnected).isMatch
        )
    }

    @Test
    fun `priority ranking selects Sleep over Work when both match`() {
        val triggers = mapOf(
            ProfileIds.SLEEP to listOf(
                TriggerRuleEntity(
                    id = 1,
                    profileId = ProfileIds.SLEEP,
                    type = TriggerType.TIME_SCHEDULE,
                    startMinuteOfDay = 23 * 60,
                    endMinuteOfDay = 6 * 60 + 30
                )
            ),
            ProfileIds.WORK to listOf(
                TriggerRuleEntity(
                    id = 2,
                    profileId = ProfileIds.WORK,
                    type = TriggerType.WIFI_SSID,
                    wifiSsid = "office-wifi"
                )
            )
        )

        // Working late at the office at 11:15 PM -> Sleep (rank 0) beats Work (rank 1)
        val lateAtOffice = ContextSnapshot(
            connectedWifiSsid = "\"office-wifi\"",
            currentTime = LocalDateTime.of(2026, 12, 4, 23, 15)
        )
        val outcome = TriggerEvaluator.resolveEffectiveProfile(
            orderedProfiles = allProfiles,
            triggersByProfileId = triggers,
            context = lateAtOffice,
            manualOverrideProfileId = null,
            baselineAutoProfileId = null
        )
        assertEquals(ProfileIds.SLEEP, outcome.activeProfile.id)
        assertEquals("sleep · until 6:30 am", outcome.badgeText)
    }

    @Test
    fun `manual override stays active while auto profile unchanged and auto-clears on trigger transition`() {
        val triggers = mapOf(
            ProfileIds.WORK to listOf(
                TriggerRuleEntity(
                    id = 1,
                    profileId = ProfileIds.WORK,
                    type = TriggerType.WIFI_SSID,
                    wifiSsid = "office-wifi"
                )
            )
        )

        // 1. User is at office (auto = Work), manually overrides to Default (baseline = Work)
        val atOffice = ContextSnapshot(
            connectedWifiSsid = "office-wifi",
            currentTime = LocalDateTime.of(2026, 12, 4, 14, 0)
        )
        val whileStillAtOffice = TriggerEvaluator.resolveEffectiveProfile(
            orderedProfiles = allProfiles,
            triggersByProfileId = triggers,
            context = atOffice,
            manualOverrideProfileId = ProfileIds.DEFAULT,
            baselineAutoProfileId = ProfileIds.WORK
        )
        assertEquals(ProfileIds.DEFAULT, whileStillAtOffice.activeProfile.id)
        assertTrue(whileStillAtOffice.isManualOverrideActive)
        assertFalse(whileStillAtOffice.shouldClearPersistedOverride)
        assertEquals("default · manual", whileStillAtOffice.badgeText)

        // 2. User leaves office (auto changes from Work -> Default) -> override auto-clears!
        val leftOffice = atOffice.copy(connectedWifiSsid = null)
        val afterLeaving = TriggerEvaluator.resolveEffectiveProfile(
            orderedProfiles = allProfiles,
            triggersByProfileId = triggers,
            context = leftOffice,
            manualOverrideProfileId = ProfileIds.DEFAULT,
            baselineAutoProfileId = ProfileIds.WORK
        )
        assertEquals(ProfileIds.DEFAULT, afterLeaving.activeProfile.id)
        assertFalse(afterLeaving.isManualOverrideActive)
        assertTrue(afterLeaving.shouldClearPersistedOverride)
        assertEquals("default", afterLeaving.badgeText)
    }
}

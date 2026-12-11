package com.aliazizdbab.cycleopstimer

import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.AlarmTone
import com.aliazizdbab.cycleopstimer.model.AlertOverrides
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.DefaultPresets
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.TimerPhase
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerMathTest {

    @Test
    fun defaultPipeOperationsPresetMatchesSpec() {
        val preset = DefaultPresets.createPipeOperationsPreset()
        assertEquals("Pipe Operations", preset.name)
        assertTrue(preset.isInfiniteLoop)
        assertEquals(2, preset.phases.size)
        assertEquals("Work | Pipe Up and Down", preset.phases[0].name)
        assertEquals(30 * 60L, preset.phases[0].durationSeconds)
        assertEquals(PhaseColorTag.GREEN, preset.phases[0].colorTag)
        assertEquals("Hold Pipe", preset.phases[1].name)
        assertEquals(5 * 60L, preset.phases[1].durationSeconds)
        assertEquals(PhaseColorTag.AMBER, preset.phases[1].colorTag)
    }

    @Test
    fun advancePastPhaseBoundaryHandlesInfiniteLoopAndOverdueJump() {
        val preset = TimerPreset(
            name = "Test",
            phases = listOf(
                TimerPhase(name = "P1", durationSeconds = 10),
                TimerPhase(name = "P2", durationSeconds = 5)
            ),
            isInfiniteLoop = true
        )

        // End of P1 with 0ms overdue -> enters P2 with full 5000ms
        val r1 = TimerMath.advancePastPhaseBoundary(preset, 0, 1, 0L)
        assertFalse(r1.completed)
        assertEquals(1, r1.state.currentPhaseIndex)
        assertEquals(1, r1.state.currentCycle)
        assertEquals(5000L, r1.state.remainingMillis)

        // End of P1 with 7000ms overdue -> skips all of P2 (5s) and enters P1 Cycle 2 with 8s left
        val r2 = TimerMath.advancePastPhaseBoundary(preset, 0, 1, 7000L)
        assertFalse(r2.completed)
        assertEquals(0, r2.state.currentPhaseIndex)
        assertEquals(2, r2.state.currentCycle)
        assertEquals(8000L, r2.state.remainingMillis)
    }

    @Test
    fun advancePastPhaseBoundaryCompletesAtFixedCycleLimit() {
        val preset = TimerPreset(
            name = "Fixed",
            phases = listOf(
                TimerPhase(name = "A", durationSeconds = 10),
                TimerPhase(name = "B", durationSeconds = 10)
            ),
            isInfiniteLoop = false,
            targetCycles = 2
        )

        val endCycle1 = TimerMath.advancePastPhaseBoundary(preset, 1, 1, 0L)
        assertFalse(endCycle1.completed)
        assertEquals(0, endCycle1.state.currentPhaseIndex)
        assertEquals(2, endCycle1.state.currentCycle)

        val endCycle2 = TimerMath.advancePastPhaseBoundary(preset, 1, 2, 0L)
        assertTrue(endCycle2.completed)
        assertEquals(TimerRunStatus.COMPLETED, endCycle2.state.status)
        assertEquals(0L, endCycle2.state.remainingMillis)
    }

    @Test
    fun skipPreviousWrapsBackToPreviousCycle() {
        val preset = DefaultPresets.createPipeOperationsPreset()
        val state = TimerMath.initialState(preset).copy(
            currentPhaseIndex = 0,
            currentCycle = 2,
            status = TimerRunStatus.RUNNING
        )
        val prev = TimerMath.skipToPreviousPhase(state)
        assertEquals(1, prev.currentPhaseIndex)
        assertEquals(1, prev.currentCycle)
        assertEquals(5 * 60 * 1000L, prev.remainingMillis)
        assertEquals(TimerRunStatus.RUNNING, prev.status)
    }

    @Test
    fun computeUpNextReturnsNullOnLastPhaseOfLastCycle() {
        val preset = TimerPreset(
            name = "Fixed",
            phases = listOf(
                TimerPhase(name = "A", durationSeconds = 60),
                TimerPhase(name = "B", durationSeconds = 30)
            ),
            isInfiniteLoop = false,
            targetCycles = 1
        )
        val onLast = TimerMath.initialState(preset).copy(currentPhaseIndex = 1, currentCycle = 1)
        val upNext = TimerMath.computeUpNext(onLast)
        assertNull(upNext.phase)
    }

    @Test
    fun resolveAlertsUsesPresetOverridesOnlyWhenEnabled() {
        val global = AppSettings(
            soundEnabled = true,
            vibrationEnabled = true,
            ttsEnabled = true,
            countdownBeepEnabled = false,
            alarmTone = AlarmTone.INDUSTRIAL_SIREN
        )
        val preset = DefaultPresets.createPipeOperationsPreset().copy(
            alertOverrides = AlertOverrides(
                enabled = true,
                soundEnabled = false,
                vibrationEnabled = true,
                ttsEnabled = false,
                countdownBeepEnabled = true,
                alarmTone = AlarmTone.HORN_PULSE
            )
        )
        val effective = TimerMath.resolveAlerts(preset, global)
        assertFalse(effective.soundEnabled)
        assertTrue(effective.vibrationEnabled)
        assertFalse(effective.ttsEnabled)
        assertTrue(effective.countdownBeepEnabled)
        assertEquals(AlarmTone.HORN_PULSE, effective.alarmTone)
    }

    @Test
    fun ttsSanitizationAndLanguageDetectionWorkForEnglishAndArabic() {
        assertEquals(
            "Work, Pipe Up and Down",
            TimerMath.sanitizeForTts("Work | Pipe Up and Down")
        )
        assertEquals("en", TimerMath.detectTtsLocale("Hold Pipe").language)
        assertEquals("ar", TimerMath.detectTtsLocale("تثبيت المواسير").language)
    }

    @Test
    fun countdownFormattingRoundsUpWholeSeconds() {
        assertEquals("30:00", TimerMath.formatCountdown(30 * 60 * 1000L))
        assertEquals("00:01", TimerMath.formatCountdown(1L))
        assertEquals("00:00", TimerMath.formatCountdown(0L))
        assertEquals("01:05:09", TimerMath.formatCountdown((3600 + 300 + 9) * 1000L))
    }
}

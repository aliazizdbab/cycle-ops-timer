package com.aliazizdbab.cycleopstimer

import com.aliazizdbab.cycleopstimer.data.SessionAccumulator
import com.aliazizdbab.cycleopstimer.model.DefaultPresets
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.SessionEventType
import com.aliazizdbab.cycleopstimer.model.SessionReportFormatter
import com.aliazizdbab.cycleopstimer.model.SessionStatus
import com.aliazizdbab.cycleopstimer.model.SessionTimelineEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionHistoryTest {

    @Test
    fun accumulatorTracksPhaseTotalsAndRunCounts() {
        val preset = DefaultPresets.createPipeOperationsPreset()
        var session = SessionAccumulator.createNewSession(
            preset = preset,
            phaseIndex = 0,
            cycle = 1,
            remainingMillis = 30 * 60_000L,
            nowWallMs = 1_700_000_000_000L
        )

        assertEquals(1, session.events.size)
        assertEquals(SessionEventType.STARTED, session.events.first().type)
        assertEquals(1, session.phaseTotals.size)
        assertEquals(1, session.phaseTotals.first().runCount)

        // Add 30 min to Work, enter Hold Pipe, add 5 min to Hold Pipe, re-enter Work
        session = SessionAccumulator.addActiveSegment(session, "Work | Pipe Up and Down", PhaseColorTag.GREEN, 30 * 60_000L)
        session = SessionAccumulator.registerPhaseEntry(session, "Hold Pipe", PhaseColorTag.AMBER)
        session = SessionAccumulator.addActiveSegment(session, "Hold Pipe", PhaseColorTag.AMBER, 5 * 60_000L)
        session = SessionAccumulator.registerPhaseEntry(session, "Work | Pipe Up and Down", PhaseColorTag.GREEN)
        session = SessionAccumulator.addActiveSegment(session, "Work | Pipe Up and Down", PhaseColorTag.GREEN, 10 * 60_000L)

        assertEquals(45 * 60_000L, session.totalActiveMillis)
        assertEquals(2, session.phaseTotals.size)
        val work = session.phaseTotals.first { it.phaseName == "Work | Pipe Up and Down" }
        val hold = session.phaseTotals.first { it.phaseName == "Hold Pipe" }
        assertEquals(40 * 60_000L, work.totalActiveMillis)
        assertEquals(2, work.runCount)
        assertEquals(5 * 60_000L, hold.totalActiveMillis)
        assertEquals(1, hold.runCount)
    }

    @Test
    fun canResumeIsTrueOnlyForStoppedSessionsWithRemainingTime() {
        val preset = DefaultPresets.createPipeOperationsPreset()
        val base = SessionAccumulator.createNewSession(
            preset = preset,
            phaseIndex = 1,
            cycle = 3,
            remainingMillis = 120_000L,
            nowWallMs = 1_700_000_000_000L
        )

        assertFalse(base.canResume) // ACTIVE
        assertTrue(base.copy(status = SessionStatus.STOPPED).canResume)
        assertFalse(base.copy(status = SessionStatus.COMPLETED, remainingMillisAtCheckpoint = 0L).canResume)
        assertFalse(base.copy(status = SessionStatus.STOPPED, remainingMillisAtCheckpoint = 0L).canResume)
    }

    @Test
    fun reportFormattersGenerateValidTextAndCsv() {
        val preset = DefaultPresets.createPipeOperationsPreset()
        val base = SessionAccumulator.createNewSession(
            preset = preset,
            phaseIndex = 0,
            cycle = 1,
            remainingMillis = 30 * 60_000L,
            nowWallMs = 1_700_000_000_000L
        ).copy(
            status = SessionStatus.STOPPED,
            endedAtMs = 1_700_001_800_000L,
            totalActiveMillis = 1_800_000L,
            currentCycle = 2,
            completedCycles = 1,
            note = "Well #14, Depth 3200m",
            events = listOf(
                SessionTimelineEvent(
                    timestampMs = 1_700_000_000_000L,
                    type = SessionEventType.STARTED,
                    phaseName = "Work | Pipe Up and Down",
                    cycleNumber = 1,
                    remainingMillis = 1_800_000L
                ),
                SessionTimelineEvent(
                    timestampMs = 1_700_001_800_000L,
                    type = SessionEventType.MANUAL_ADJUST,
                    phaseName = "Hold Pipe",
                    cycleNumber = 2,
                    remainingMillis = 180_000L,
                    previousRemainingMillis = 300_000L
                )
            )
        )

        val enText = SessionReportFormatter.formatPlainTextReport(base, isArabic = false)
        assertTrue(enText.contains("Pipe Operations"))
        assertTrue(enText.contains("Cycle 2 (1 completed)"))
        assertTrue(enText.contains("Well #14, Depth 3200m"))
        assertTrue(enText.contains("05:00 -> 03:00"))

        val arText = SessionReportFormatter.formatPlainTextReport(base, isArabic = true)
        assertTrue(arText.contains("تقرير تشغيل"))
        assertTrue(arText.contains("Pipe Operations"))
        assertTrue(arText.contains("الدورة 2 (1 مكتملة)"))

        val csv = SessionReportFormatter.formatCsvReport(base)
        assertTrue(csv.startsWith("Timestamp,Event,Preset,Cycle,Phase,Remaining,PreviousRemaining,Note"))
        assertTrue(csv.contains("MANUAL_ADJUST"))
        assertTrue(csv.contains("\"Well #14, Depth 3200m\""))
    }
}

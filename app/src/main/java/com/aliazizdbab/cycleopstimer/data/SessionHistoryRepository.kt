package com.aliazizdbab.cycleopstimer.data

import android.content.Context
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.PhaseDurationSummary
import com.aliazizdbab.cycleopstimer.model.SessionEventType
import com.aliazizdbab.cycleopstimer.model.SessionStatus
import com.aliazizdbab.cycleopstimer.model.SessionTimelineEvent
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerSessionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SessionHistoryRepository(private val context: Context) {

    companion object {
        private const val HISTORY_FILE_NAME = "session_history.json"
        private const val MAX_SESSIONS = 500
        const val MIN_SAVE_ACTIVE_MILLIS = 5_000L
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private val historyFile: File
        get() = File(context.filesDir, HISTORY_FILE_NAME)

    private val _sessions = MutableStateFlow<List<TimerSessionRecord>>(emptyList())
    val sessionsFlow: StateFlow<List<TimerSessionRecord>> = _sessions.asStateFlow()

    init {
        loadFromDiskSync()
    }

    private fun loadFromDiskSync() {
        val loaded = runCatching {
            if (!historyFile.exists()) return@runCatching emptyList<TimerSessionRecord>()
            val text = historyFile.readText()
            if (text.isBlank()) emptyList() else json.decodeFromString<List<TimerSessionRecord>>(text)
        }.getOrDefault(emptyList())
        _sessions.value = loaded.sortedByDescending { it.lastUpdatedAtMs }
    }

    suspend fun getSessionById(sessionId: String): TimerSessionRecord? = mutex.withLock {
        _sessions.value.firstOrNull { it.id == sessionId }
    }

    suspend fun upsertSession(record: TimerSessionRecord) = mutex.withLock {
        val mutable = _sessions.value.toMutableList()
        val idx = mutable.indexOfFirst { it.id == record.id }
        if (idx >= 0) {
            mutable[idx] = record
        } else {
            mutable.add(0, record)
        }
        val sorted = mutable.sortedByDescending { it.lastUpdatedAtMs }.take(MAX_SESSIONS)
        persistLocked(sorted)
    }

    suspend fun deleteSession(sessionId: String) = mutex.withLock {
        val updated = _sessions.value.filterNot { it.id == sessionId }
        persistLocked(updated)
    }

    suspend fun clearAllSessions(keepActiveSessionId: String? = null) = mutex.withLock {
        val updated = if (keepActiveSessionId != null) {
            _sessions.value.filter { it.id == keepActiveSessionId }
        } else {
            emptyList()
        }
        persistLocked(updated)
    }

    suspend fun updateSessionNote(sessionId: String, note: String) = mutex.withLock {
        val updated = _sessions.value.map { s ->
            if (s.id == sessionId) s.copy(note = note.trim()) else s
        }
        persistLocked(updated)
    }

    suspend fun finalizeOrDiscardSession(
        sessionId: String,
        finalRecord: TimerSessionRecord
    ) = mutex.withLock {
        val mutable = _sessions.value.toMutableList()
        val shouldDiscard = finalRecord.status == SessionStatus.STOPPED &&
            finalRecord.totalActiveMillis < MIN_SAVE_ACTIVE_MILLIS &&
            finalRecord.completedCycles == 0 &&
            finalRecord.note.isBlank()

        if (shouldDiscard) {
            mutable.removeAll { it.id == sessionId }
        } else {
            val idx = mutable.indexOfFirst { it.id == sessionId }
            if (idx >= 0) {
                mutable[idx] = finalRecord
            } else {
                mutable.add(0, finalRecord)
            }
        }
        val sorted = mutable.sortedByDescending { it.lastUpdatedAtMs }.take(MAX_SESSIONS)
        persistLocked(sorted)
    }

    private suspend fun persistLocked(list: List<TimerSessionRecord>) {
        _sessions.value = list
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = File(context.filesDir, "$HISTORY_FILE_NAME.tmp")
                tmp.writeText(json.encodeToString(list))
                if (!tmp.renameTo(historyFile)) {
                    historyFile.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        }
    }
}

/**
 * Pure helper for accumulating per-phase duration summaries and appending audit events.
 */
object SessionAccumulator {

    fun createNewSession(
        preset: TimerPreset,
        phaseIndex: Int,
        cycle: Int,
        remainingMillis: Long,
        nowWallMs: Long
    ): TimerSessionRecord {
        val phase = preset.phases.getOrNull(phaseIndex) ?: preset.phases.first()
        val startEvent = SessionTimelineEvent(
            timestampMs = nowWallMs,
            type = SessionEventType.STARTED,
            phaseName = phase.name,
            phaseColorTag = phase.colorTag,
            cycleNumber = cycle,
            remainingMillis = remainingMillis
        )
        return TimerSessionRecord(
            presetId = preset.id,
            presetName = preset.name,
            presetSnapshot = preset,
            startedAtMs = nowWallMs,
            lastUpdatedAtMs = nowWallMs,
            endedAtMs = null,
            status = SessionStatus.ACTIVE,
            totalActiveMillis = 0L,
            currentPhaseIndex = phaseIndex,
            currentPhaseName = phase.name,
            currentCycle = cycle,
            completedCycles = (cycle - 1).coerceAtLeast(0),
            remainingMillisAtCheckpoint = remainingMillis,
            phaseDurationMillisAtCheckpoint = phase.durationMillis,
            phaseTotals = listOf(
                PhaseDurationSummary(
                    phaseName = phase.name,
                    colorTag = phase.colorTag,
                    totalActiveMillis = 0L,
                    runCount = 1
                )
            ),
            events = listOf(startEvent)
        )
    }

    fun addActiveSegment(
        record: TimerSessionRecord,
        phaseName: String,
        colorTag: PhaseColorTag,
        elapsedMillis: Long,
        incrementRunCount: Boolean = false
    ): TimerSessionRecord {
        val safeElapsed = elapsedMillis.coerceAtLeast(0L)
        val totals = record.phaseTotals.toMutableList()
        val existingIdx = totals.indexOfFirst { it.phaseName == phaseName }
        if (existingIdx >= 0) {
            val prev = totals[existingIdx]
            totals[existingIdx] = prev.copy(
                totalActiveMillis = prev.totalActiveMillis + safeElapsed,
                runCount = prev.runCount + if (incrementRunCount) 1 else 0
            )
        } else {
            totals.add(
                PhaseDurationSummary(
                    phaseName = phaseName,
                    colorTag = colorTag,
                    totalActiveMillis = safeElapsed,
                    runCount = if (incrementRunCount) 1 else 1
                )
            )
        }
        return record.copy(
            totalActiveMillis = record.totalActiveMillis + safeElapsed,
            phaseTotals = totals
        )
    }

    fun registerPhaseEntry(
        record: TimerSessionRecord,
        phaseName: String,
        colorTag: PhaseColorTag
    ): TimerSessionRecord {
        val totals = record.phaseTotals.toMutableList()
        val existingIdx = totals.indexOfFirst { it.phaseName == phaseName }
        if (existingIdx >= 0) {
            val prev = totals[existingIdx]
            totals[existingIdx] = prev.copy(runCount = prev.runCount + 1)
        } else {
            totals.add(
                PhaseDurationSummary(
                    phaseName = phaseName,
                    colorTag = colorTag,
                    totalActiveMillis = 0L,
                    runCount = 1
                )
            )
        }
        return record.copy(phaseTotals = totals)
    }
}

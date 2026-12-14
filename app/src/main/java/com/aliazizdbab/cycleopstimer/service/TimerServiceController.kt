package com.aliazizdbab.cycleopstimer.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.aliazizdbab.cycleopstimer.data.AppPreferencesRepository
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.DefaultPresets
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import com.aliazizdbab.cycleopstimer.model.TimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TimerServiceController(
    private val context: Context,
    private val repository: AppPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _timerState = MutableStateFlow(
        TimerMath.initialState(DefaultPresets.createPipeOperationsPreset())
    )
    val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

    init {
        scope.launch {
            restoreInitialStateIfNeeded()
        }
    }

    internal fun publishState(state: TimerState) {
        _timerState.value = state
    }

    private suspend fun restoreInitialStateIfNeeded() {
        val snapshot = repository.loadTimerSnapshot()
        val presets = repository.getPresets()
        if (snapshot != null && (snapshot.statusName == TimerRunStatus.RUNNING.name || snapshot.statusName == TimerRunStatus.PAUSED.name)) {
            val preset = presets.firstOrNull { it.id == snapshot.presetId } ?: repository.getSelectedPreset()
            if (snapshot.statusName == TimerRunStatus.RUNNING.name) {
                // Re-attach foreground service so it seamlessly resumes tracking from persisted deadline
                sendServiceCommand(TimerForegroundService.ACTION_RESTORE)
                return
            } else {
                val safeIdx = snapshot.currentPhaseIndex.coerceIn(0, (preset.phases.size - 1).coerceAtLeast(0))
                val phaseDur = preset.phases.getOrNull(safeIdx)?.durationMillis ?: 0L
                _timerState.value = TimerState(
                    preset = preset,
                    currentPhaseIndex = safeIdx,
                    currentCycle = snapshot.currentCycle.coerceAtLeast(1),
                    remainingMillis = snapshot.remainingMillisWhenPaused.coerceIn(0L, phaseDur),
                    phaseDurationMillis = phaseDur,
                    status = TimerRunStatus.PAUSED
                )
                return
            }
        }
        val selected = repository.getSelectedPreset()
        _timerState.value = TimerMath.initialState(selected)
    }

    fun startOrResume() {
        val current = _timerState.value
        val action = when (current.status) {
            TimerRunStatus.PAUSED -> TimerForegroundService.ACTION_RESUME
            else -> TimerForegroundService.ACTION_START
        }
        sendServiceCommand(action, current.preset.id)
    }

    fun pause() {
        sendServiceCommand(TimerForegroundService.ACTION_PAUSE)
    }

    fun reset() {
        sendServiceCommand(TimerForegroundService.ACTION_RESET)
    }

    fun stop() {
        sendServiceCommand(TimerForegroundService.ACTION_STOP)
    }

    fun nextPhase() {
        val current = _timerState.value
        if (current.status == TimerRunStatus.RUNNING || current.status == TimerRunStatus.PAUSED) {
            sendServiceCommand(TimerForegroundService.ACTION_NEXT_PHASE)
        } else {
            val res = TimerMath.skipToNextPhase(current)
            _timerState.value = res.state
        }
    }

    fun previousPhase() {
        val current = _timerState.value
        if (current.status == TimerRunStatus.RUNNING || current.status == TimerRunStatus.PAUSED) {
            sendServiceCommand(TimerForegroundService.ACTION_PREV_PHASE)
        } else {
            _timerState.value = TimerMath.skipToPreviousPhase(current)
        }
    }

    /**
     * One-time manual adjustment of the active phase's remaining time without modifying the preset.
     */
    fun adjustRemainingMillis(newRemainingMillis: Long) {
        val current = _timerState.value
        val maxMillis = current.phaseDurationMillis.coerceAtLeast(1_000L)
        val clamped = newRemainingMillis.coerceIn(1_000L, maxMillis)
        if (current.status == TimerRunStatus.RUNNING || current.status == TimerRunStatus.PAUSED) {
            val intent = Intent(context, TimerForegroundService::class.java).apply {
                action = TimerForegroundService.ACTION_SET_REMAINING
                putExtra(TimerForegroundService.EXTRA_REMAINING_MILLIS, clamped)
            }
            context.startService(intent)
        } else {
            _timerState.value = current.copy(
                remainingMillis = clamped,
                status = TimerRunStatus.IDLE
            )
        }
    }

    fun resumeFromSession(sessionId: String) {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_RESUME_SESSION
            putExtra(TimerForegroundService.EXTRA_SESSION_ID, sessionId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun selectAndLoadPreset(preset: TimerPreset) {
        scope.launch {
            repository.selectPreset(preset.id)
            if (_timerState.value.status == TimerRunStatus.RUNNING || _timerState.value.status == TimerRunStatus.PAUSED) {
                sendServiceCommand(TimerForegroundService.ACTION_LOAD_PRESET, preset.id)
            } else {
                repository.saveTimerSnapshot(null)
                _timerState.value = TimerMath.initialState(preset)
            }
        }
    }

    fun syncPresetEdits(updatedPresets: List<TimerPreset>) {
        val current = _timerState.value
        val updatedMatch = updatedPresets.firstOrNull { it.id == current.preset.id }
        if (updatedMatch == null) {
            val fallback = updatedPresets.firstOrNull() ?: DefaultPresets.createPipeOperationsPreset()
            if (current.status == TimerRunStatus.RUNNING || current.status == TimerRunStatus.PAUSED) {
                sendServiceCommand(TimerForegroundService.ACTION_LOAD_PRESET, fallback.id)
            } else {
                _timerState.value = TimerMath.initialState(fallback)
            }
        } else if (current.status == TimerRunStatus.IDLE || current.status == TimerRunStatus.COMPLETED) {
            _timerState.value = TimerMath.initialState(updatedMatch)
        } else {
            // Preserve live countdown while updating names/colors/cycles/alert overrides
            val safeIdx = current.currentPhaseIndex.coerceIn(0, (updatedMatch.phases.size - 1).coerceAtLeast(0))
            _timerState.value = current.copy(
                preset = updatedMatch,
                currentPhaseIndex = safeIdx
            )
            sendServiceCommand(TimerForegroundService.ACTION_SYNC_PRESET, updatedMatch.id)
        }
    }

    private fun sendServiceCommand(action: String, presetId: String? = null) {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            this.action = action
            if (presetId != null) {
                putExtra(TimerForegroundService.EXTRA_PRESET_ID, presetId)
            }
        }
        val needsForegroundStart = action == TimerForegroundService.ACTION_START ||
            action == TimerForegroundService.ACTION_RESUME ||
            action == TimerForegroundService.ACTION_RESTORE
        if (needsForegroundStart) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
    }
}

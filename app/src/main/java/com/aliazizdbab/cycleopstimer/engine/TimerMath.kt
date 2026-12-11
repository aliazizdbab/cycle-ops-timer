package com.aliazizdbab.cycleopstimer.engine

import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.EffectiveAlertConfig
import com.aliazizdbab.cycleopstimer.model.TimerPhase
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import com.aliazizdbab.cycleopstimer.model.TimerState
import java.util.Locale

data class UpNextInfo(
    val phase: TimerPhase?,
    val isNextCycle: Boolean,
    val nextCycleNumber: Int
)

data class AdvanceResult(
    val state: TimerState,
    val phaseChanged: Boolean,
    val completed: Boolean
)

object TimerMath {

    private val ARABIC_CHAR_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    fun initialState(preset: TimerPreset): TimerState {
        val firstDuration = preset.phases.firstOrNull()?.durationMillis ?: 0L
        return TimerState(
            preset = preset,
            currentPhaseIndex = 0,
            currentCycle = 1,
            remainingMillis = firstDuration,
            phaseDurationMillis = firstDuration,
            status = TimerRunStatus.IDLE
        )
    }

    /**
     * Advances a running timer by [overdueMillis] past the current phase boundary.
     * Handles jumping across multiple phases cleanly if the device slept or process restarted.
     */
    fun advancePastPhaseBoundary(
        preset: TimerPreset,
        currentPhaseIndex: Int,
        currentCycle: Int,
        overdueMillis: Long
    ): AdvanceResult {
        if (preset.phases.isEmpty()) {
            return AdvanceResult(
                state = initialState(preset).copy(status = TimerRunStatus.COMPLETED, remainingMillis = 0L),
                phaseChanged = false,
                completed = true
            )
        }

        var phaseIdx = currentPhaseIndex
        var cycle = currentCycle
        var leftover = overdueMillis.coerceAtLeast(0L)

        while (true) {
            if (phaseIdx + 1 < preset.phases.size) {
                phaseIdx += 1
            } else {
                if (!preset.isInfiniteLoop && cycle >= preset.targetCycles.coerceAtLeast(1)) {
                    val lastDuration = preset.phases.last().durationMillis
                    return AdvanceResult(
                        state = TimerState(
                            preset = preset,
                            currentPhaseIndex = preset.phases.lastIndex,
                            currentCycle = cycle,
                            remainingMillis = 0L,
                            phaseDurationMillis = lastDuration,
                            status = TimerRunStatus.COMPLETED
                        ),
                        phaseChanged = true,
                        completed = true
                    )
                }
                phaseIdx = 0
                cycle += 1
            }

            val nextDuration = preset.phases[phaseIdx].durationMillis
            if (leftover < nextDuration) {
                return AdvanceResult(
                    state = TimerState(
                        preset = preset,
                        currentPhaseIndex = phaseIdx,
                        currentCycle = cycle,
                        remainingMillis = nextDuration - leftover,
                        phaseDurationMillis = nextDuration,
                        status = TimerRunStatus.RUNNING
                    ),
                    phaseChanged = true,
                    completed = false
                )
            }
            leftover -= nextDuration
        }
    }

    fun skipToNextPhase(state: TimerState): AdvanceResult {
        val preset = state.preset
        if (preset.phases.isEmpty()) {
            return AdvanceResult(state, phaseChanged = false, completed = false)
        }
        val keepRunning = state.status == TimerRunStatus.RUNNING
        val result = advancePastPhaseBoundary(
            preset = preset,
            currentPhaseIndex = state.currentPhaseIndex,
            currentCycle = state.currentCycle,
            overdueMillis = 0L
        )
        if (result.completed) {
            return result
        }
        val nextStatus = when {
            keepRunning -> TimerRunStatus.RUNNING
            state.status == TimerRunStatus.PAUSED -> TimerRunStatus.PAUSED
            else -> TimerRunStatus.IDLE
        }
        return result.copy(state = result.state.copy(status = nextStatus))
    }

    fun skipToPreviousPhase(state: TimerState): TimerState {
        val preset = state.preset
        if (preset.phases.isEmpty()) return state

        val targetStatus = when (state.status) {
            TimerRunStatus.RUNNING -> TimerRunStatus.RUNNING
            TimerRunStatus.PAUSED -> TimerRunStatus.PAUSED
            TimerRunStatus.COMPLETED -> TimerRunStatus.IDLE
            TimerRunStatus.IDLE -> TimerRunStatus.IDLE
        }

        val (prevIndex, prevCycle) = when {
            state.currentPhaseIndex > 0 -> state.currentPhaseIndex - 1 to state.currentCycle
            state.currentCycle > 1 -> preset.phases.lastIndex to (state.currentCycle - 1)
            else -> 0 to 1
        }
        val duration = preset.phases[prevIndex].durationMillis
        return state.copy(
            currentPhaseIndex = prevIndex,
            currentCycle = prevCycle,
            remainingMillis = duration,
            phaseDurationMillis = duration,
            status = targetStatus
        )
    }

    fun computeUpNext(state: TimerState): UpNextInfo {
        val phases = state.preset.phases
        if (phases.isEmpty()) return UpNextInfo(null, false, state.currentCycle)

        return if (state.currentPhaseIndex + 1 < phases.size) {
            UpNextInfo(
                phase = phases[state.currentPhaseIndex + 1],
                isNextCycle = false,
                nextCycleNumber = state.currentCycle
            )
        } else if (state.preset.isInfiniteLoop || state.currentCycle < state.preset.targetCycles.coerceAtLeast(1)) {
            UpNextInfo(
                phase = phases.first(),
                isNextCycle = true,
                nextCycleNumber = state.currentCycle + 1
            )
        } else {
            UpNextInfo(
                phase = null,
                isNextCycle = false,
                nextCycleNumber = state.currentCycle
            )
        }
    }

    fun resolveAlerts(preset: TimerPreset, settings: AppSettings): EffectiveAlertConfig {
        val overrides = preset.alertOverrides
        return if (overrides != null && overrides.enabled) {
            EffectiveAlertConfig(
                soundEnabled = overrides.soundEnabled,
                vibrationEnabled = overrides.vibrationEnabled,
                ttsEnabled = overrides.ttsEnabled,
                countdownBeepEnabled = overrides.countdownBeepEnabled,
                alarmTone = overrides.alarmTone,
                customRingtoneUri = overrides.customRingtoneUri ?: settings.customRingtoneUri,
                alertVolumePercent = settings.alertVolumePercent,
                overrideAlarmVolume = settings.overrideAlarmVolume
            )
        } else {
            EffectiveAlertConfig(
                soundEnabled = settings.soundEnabled,
                vibrationEnabled = settings.vibrationEnabled,
                ttsEnabled = settings.ttsEnabled,
                countdownBeepEnabled = settings.countdownBeepEnabled,
                alarmTone = settings.alarmTone,
                customRingtoneUri = settings.customRingtoneUri,
                alertVolumePercent = settings.alertVolumePercent,
                overrideAlarmVolume = settings.overrideAlarmVolume
            )
        }
    }

    /**
     * Formats milliseconds for display. Always rounds UP to the next whole second while > 0
     * so "00:00" only appears at exact completion and countdown transitions feel crisp.
     */
    fun formatCountdown(millis: Long, alwaysShowHours: Boolean = false): String {
        val totalSeconds = if (millis <= 0L) 0L else (millis + 999L) / 1000L
        return formatDurationSeconds(totalSeconds, alwaysShowHours)
    }

    fun formatDurationSeconds(totalSeconds: Long, alwaysShowHours: Boolean = false): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L || alwaysShowHours) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Converts visual separators like "|" or "/" into natural spoken pauses for TTS.
     */
    fun sanitizeForTts(rawPhaseName: String): String {
        return rawPhaseName
            .replace(Regex("\\s*[|/\u2014\u2013]\\s*"), ", ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Detects Arabic script inside a phase name so Arabic phases speak with an Arabic voice
     * and English phases speak with an English voice regardless of current UI locale.
     */
    fun detectTtsLocale(text: String): Locale {
        return if (ARABIC_CHAR_REGEX.containsMatchIn(text)) {
            Locale.forLanguageTag("ar")
        } else {
            Locale.US
        }
    }
}

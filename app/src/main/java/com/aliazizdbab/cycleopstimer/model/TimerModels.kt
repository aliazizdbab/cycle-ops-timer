package com.aliazizdbab.cycleopstimer.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PhaseColorTag(val argbHex: Long, val surfaceTintHex: Long) {
    GREEN(0xFF22C55E, 0xFF0E291A),
    AMBER(0xFFF59E0B, 0xFF2B200B),
    RED(0xFFEF4444, 0xFF2E1214),
    CYAN(0xFF06B6D4, 0xFF0A262D),
    BLUE(0xFF3B82F6, 0xFF102038),
    ORANGE(0xFFF97316, 0xFF2D1A0C),
    PURPLE(0xFFA855F7, 0xFF231333),
    TEAL(0xFF14B8A6, 0xFF0C2725)
}

@Serializable
enum class AlarmTone {
    SYSTEM_ALARM,
    SYSTEM_NOTIFICATION,
    CUSTOM_RINGTONE,
    INDUSTRIAL_SIREN,
    DUAL_BEEP,
    HORN_PULSE
}

@Serializable
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    ARABIC("ar")
}

@Serializable
data class TimerPhase(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val durationSeconds: Long,
    val colorTag: PhaseColorTag = PhaseColorTag.GREEN
) {
    val durationMillis: Long
        get() = durationSeconds.coerceAtLeast(1L) * 1000L
}

@Serializable
data class AlertOverrides(
    val enabled: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val countdownBeepEnabled: Boolean = true,
    val alarmTone: AlarmTone = AlarmTone.SYSTEM_ALARM,
    val customRingtoneUri: String? = null
)

@Serializable
data class TimerPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phases: List<TimerPhase>,
    val isInfiniteLoop: Boolean = true,
    val targetCycles: Int = 10,
    val alertOverrides: AlertOverrides? = null,
    val sortOrder: Int = 0
)

@Serializable
data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val countdownBeepEnabled: Boolean = true,
    val alarmTone: AlarmTone = AlarmTone.SYSTEM_ALARM,
    val customRingtoneUri: String? = null,
    val customRingtoneName: String? = null,
    val alertVolumePercent: Int = 100,
    val overrideAlarmVolume: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showOverLockScreen: Boolean = true,
    val autoCheckUpdatesOnLaunch: Boolean = true
)

data class EffectiveAlertConfig(
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val ttsEnabled: Boolean,
    val countdownBeepEnabled: Boolean,
    val alarmTone: AlarmTone,
    val customRingtoneUri: String? = null,
    val alertVolumePercent: Int = 100,
    val overrideAlarmVolume: Boolean = true
)

enum class TimerRunStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

data class TimerState(
    val preset: TimerPreset,
    val currentPhaseIndex: Int = 0,
    val currentCycle: Int = 1,
    val remainingMillis: Long = preset.phases.firstOrNull()?.durationMillis ?: 0L,
    val phaseDurationMillis: Long = preset.phases.firstOrNull()?.durationMillis ?: 0L,
    val status: TimerRunStatus = TimerRunStatus.IDLE
) {
    val currentPhase: TimerPhase?
        get() = preset.phases.getOrNull(currentPhaseIndex)

    val progressFraction: Float
        get() {
            if (phaseDurationMillis <= 0L) return 0f
            val elapsed = (phaseDurationMillis - remainingMillis).coerceIn(0L, phaseDurationMillis)
            return elapsed.toFloat() / phaseDurationMillis.toFloat()
        }
}

@Serializable
data class PersistedTimerSnapshot(
    val presetId: String,
    val currentPhaseIndex: Int,
    val currentCycle: Int,
    val statusName: String,
    val remainingMillisWhenPaused: Long,
    val phaseEndElapsedRealtimeMs: Long,
    val phaseEndWallClockMs: Long,
    val activeSessionId: String? = null
)

object DefaultPresets {
    const val PIPE_OPERATIONS_ID = "default_pipe_operations"

    fun createPipeOperationsPreset(): TimerPreset = TimerPreset(
        id = PIPE_OPERATIONS_ID,
        name = "Pipe Operations",
        phases = listOf(
            TimerPhase(
                id = "default_phase_work",
                name = "Work | Pipe Up and Down",
                durationSeconds = 30 * 60L,
                colorTag = PhaseColorTag.GREEN
            ),
            TimerPhase(
                id = "default_phase_hold",
                name = "Hold Pipe",
                durationSeconds = 5 * 60L,
                colorTag = PhaseColorTag.AMBER
            )
        ),
        isInfiniteLoop = true,
        targetCycles = 10,
        alertOverrides = null,
        sortOrder = 0
    )
}

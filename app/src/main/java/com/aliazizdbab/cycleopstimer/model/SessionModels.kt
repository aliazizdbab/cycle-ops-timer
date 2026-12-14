package com.aliazizdbab.cycleopstimer.model

import com.aliazizdbab.cycleopstimer.engine.TimerMath
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
enum class SessionStatus {
    ACTIVE,
    PAUSED,
    STOPPED,
    COMPLETED
}

@Serializable
enum class SessionEventType {
    STARTED,
    PHASE_CHANGED,
    PHASE_SKIPPED_NEXT,
    PHASE_SKIPPED_PREV,
    CYCLE_COMPLETED,
    PAUSED,
    RESUMED,
    MANUAL_ADJUST,
    STOPPED,
    COMPLETED
}

@Serializable
data class SessionTimelineEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val type: SessionEventType,
    val phaseName: String,
    val phaseColorTag: PhaseColorTag = PhaseColorTag.GREEN,
    val cycleNumber: Int,
    val remainingMillis: Long = 0L,
    val previousRemainingMillis: Long? = null
)

@Serializable
data class PhaseDurationSummary(
    val phaseName: String,
    val colorTag: PhaseColorTag,
    val totalActiveMillis: Long,
    val runCount: Int
)

@Serializable
data class TimerSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val presetId: String,
    val presetName: String,
    val presetSnapshot: TimerPreset,
    val startedAtMs: Long,
    val lastUpdatedAtMs: Long,
    val endedAtMs: Long? = null,
    val status: SessionStatus = SessionStatus.ACTIVE,
    val totalActiveMillis: Long = 0L,
    val currentPhaseIndex: Int = 0,
    val currentPhaseName: String = "",
    val currentCycle: Int = 1,
    val completedCycles: Int = 0,
    val remainingMillisAtCheckpoint: Long = 0L,
    val phaseDurationMillisAtCheckpoint: Long = 0L,
    val phaseTotals: List<PhaseDurationSummary> = emptyList(),
    val events: List<SessionTimelineEvent> = emptyList(),
    val note: String = ""
) {
    val canResume: Boolean
        get() = status == SessionStatus.STOPPED && remainingMillisAtCheckpoint > 0L

    val totalElapsedWallMillis: Long
        get() = ((endedAtMs ?: lastUpdatedAtMs) - startedAtMs).coerceAtLeast(0L)
}

object SessionReportFormatter {

    fun formatTimestamp(ms: Long, locale: Locale = Locale.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", locale)
        return fmt.format(Date(ms))
    }

    fun formatShortDateTime(ms: Long, locale: Locale = Locale.getDefault()): String {
        val fmt = SimpleDateFormat("dd MMM yyyy · HH:mm", locale)
        return fmt.format(Date(ms))
    }

    fun formatTimeOnly(ms: Long, locale: Locale = Locale.getDefault()): String {
        val fmt = SimpleDateFormat("HH:mm:ss", locale)
        return fmt.format(Date(ms))
    }

    fun formatPlainTextReport(session: TimerSessionRecord, isArabic: Boolean = false): String {
        val sb = StringBuilder()
        val loc = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        val activeDuration = TimerMath.formatDurationSeconds(session.totalActiveMillis / 1000L, alwaysShowHours = true)
        val remStr = TimerMath.formatCountdown(session.remainingMillisAtCheckpoint)

        if (isArabic) {
            sb.appendLine("📋 تقرير تشغيل — Cycle Ops Timer")
            sb.appendLine("━━━━━━━━━━━━━━━━━━━━━━")
            sb.appendLine("الـ Preset: ${session.presetName}")
            sb.appendLine("الحالة: ${statusLabel(session.status, true)}")
            sb.appendLine("وقت البدء: ${formatTimestamp(session.startedAtMs, Locale.US)}")
            session.endedAtMs?.let {
                sb.appendLine("وقت الانتهاء: ${formatTimestamp(it, Locale.US)}")
            }
            sb.appendLine("المدة الفعلية: $activeDuration")
            sb.appendLine("الدورات: الدورة ${session.currentCycle} (${session.completedCycles} مكتملة)")
            if (session.status != SessionStatus.COMPLETED && session.currentPhaseName.isNotBlank()) {
                sb.appendLine("آخر نقطة توقف: ${session.currentPhaseName} (متبقي $remStr)")
            }
            if (session.note.isNotBlank()) {
                sb.appendLine("ملاحظة: ${session.note.trim()}")
            }
            if (session.phaseTotals.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("ملخص المراحل:")
                session.phaseTotals.forEach { p ->
                    val dur = TimerMath.formatDurationSeconds(p.totalActiveMillis / 1000L, alwaysShowHours = p.totalActiveMillis >= 3600_000L)
                    sb.appendLine("• ${p.phaseName}: $dur (${p.runCount}x)")
                }
            }
            if (session.events.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("الخط الزمني للأحداث:")
                session.events.forEach { ev ->
                    sb.appendLine("[${formatTimeOnly(ev.timestampMs, Locale.US)}] ${eventLine(ev, true)}")
                }
            }
        } else {
            sb.appendLine("Cycle Ops Timer — Operations Report")
            sb.appendLine("===================================")
            sb.appendLine("Preset: ${session.presetName}")
            sb.appendLine("Status: ${statusLabel(session.status, false)}")
            sb.appendLine("Started: ${formatTimestamp(session.startedAtMs, loc)}")
            session.endedAtMs?.let {
                sb.appendLine("Ended: ${formatTimestamp(it, loc)}")
            }
            sb.appendLine("Active Duration: $activeDuration")
            sb.appendLine("Cycles: Cycle ${session.currentCycle} (${session.completedCycles} completed)")
            if (session.status != SessionStatus.COMPLETED && session.currentPhaseName.isNotBlank()) {
                sb.appendLine("Last Checkpoint: ${session.currentPhaseName} ($remStr left)")
            }
            if (session.note.isNotBlank()) {
                sb.appendLine("Note: ${session.note.trim()}")
            }
            if (session.phaseTotals.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Phase Breakdown:")
                session.phaseTotals.forEach { p ->
                    val dur = TimerMath.formatDurationSeconds(p.totalActiveMillis / 1000L, alwaysShowHours = p.totalActiveMillis >= 3600_000L)
                    sb.appendLine("- ${p.phaseName}: $dur (${p.runCount}x)")
                }
            }
            if (session.events.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Audit Timeline:")
                session.events.forEach { ev ->
                    sb.appendLine("[${formatTimeOnly(ev.timestampMs, loc)}] ${eventLine(ev, false)}")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    fun formatCsvReport(session: TimerSessionRecord): String {
        val sb = StringBuilder()
        sb.appendLine("Timestamp,Event,Preset,Cycle,Phase,Remaining,PreviousRemaining,Note")
        val noteEsc = csvEscape(session.note)
        val presetEsc = csvEscape(session.presetName)
        session.events.forEach { ev ->
            val ts = formatTimestamp(ev.timestampMs, Locale.US)
            val rem = TimerMath.formatCountdown(ev.remainingMillis)
            val prevRem = ev.previousRemainingMillis?.let { TimerMath.formatCountdown(it) } ?: ""
            sb.appendLine(
                "${csvEscape(ts)},${ev.type.name},$presetEsc,${ev.cycleNumber},${csvEscape(ev.phaseName)},$rem,$prevRem,$noteEsc"
            )
        }
        return sb.toString()
    }

    private fun statusLabel(status: SessionStatus, isArabic: Boolean): String = when (status) {
        SessionStatus.ACTIVE -> if (isArabic) "نشط الآن" else "Active"
        SessionStatus.PAUSED -> if (isArabic) "متوقف مؤقتاً" else "Paused"
        SessionStatus.STOPPED -> if (isArabic) "متوقف" else "Stopped"
        SessionStatus.COMPLETED -> if (isArabic) "مكتمل" else "Completed"
    }

    private fun eventLine(ev: SessionTimelineEvent, isArabic: Boolean): String {
        val rem = TimerMath.formatCountdown(ev.remainingMillis)
        return when (ev.type) {
            SessionEventType.STARTED -> if (isArabic) "بدء التشغيل · ${ev.phaseName} (الدورة ${ev.cycleNumber})" else "Started · ${ev.phaseName} (Cycle ${ev.cycleNumber})"
            SessionEventType.PHASE_CHANGED -> if (isArabic) "انتقال تلقائي ← ${ev.phaseName} (الدورة ${ev.cycleNumber})" else "Phase Changed -> ${ev.phaseName} (Cycle ${ev.cycleNumber})"
            SessionEventType.PHASE_SKIPPED_NEXT -> if (isArabic) "تخطي للتالي ← ${ev.phaseName} (الدورة ${ev.cycleNumber})" else "Skipped Next -> ${ev.phaseName} (Cycle ${ev.cycleNumber})"
            SessionEventType.PHASE_SKIPPED_PREV -> if (isArabic) "رجوع للسابق ← ${ev.phaseName} (الدورة ${ev.cycleNumber})" else "Skipped Previous -> ${ev.phaseName} (Cycle ${ev.cycleNumber})"
            SessionEventType.CYCLE_COMPLETED -> if (isArabic) "اكتمال دورة · بدء الدورة ${ev.cycleNumber} (${ev.phaseName})" else "Cycle Completed · Started Cycle ${ev.cycleNumber} (${ev.phaseName})"
            SessionEventType.PAUSED -> if (isArabic) "إيقاف مؤقت · ${ev.phaseName} (متبقي $rem)" else "Paused · ${ev.phaseName} ($rem left)"
            SessionEventType.RESUMED -> if (isArabic) "استئناف · ${ev.phaseName} (الدورة ${ev.cycleNumber} · متبقي $rem)" else "Resumed · ${ev.phaseName} (Cycle ${ev.cycleNumber} · $rem left)"
            SessionEventType.MANUAL_ADJUST -> {
                val prev = ev.previousRemainingMillis?.let { TimerMath.formatCountdown(it) } ?: "?"
                if (isArabic) "تعديل يدوي للدائرة · ${ev.phaseName} ($prev ← $rem)" else "Manual Ring Adjust · ${ev.phaseName} ($prev -> $rem)"
            }
            SessionEventType.STOPPED -> if (isArabic) "إيقاف · ${ev.phaseName} (الدورة ${ev.cycleNumber} · متبقي $rem)" else "Stopped · ${ev.phaseName} (Cycle ${ev.cycleNumber} · $rem left)"
            SessionEventType.COMPLETED -> if (isArabic) "اكتمال جميع الدورات (${ev.cycleNumber})" else "All Cycles Completed (${ev.cycleNumber})"
        }
    }

    private fun csvEscape(raw: String): String {
        val cleaned = raw.replace("\r\n", " ").replace("\n", " ")
        return if (cleaned.contains(',') || cleaned.contains('"')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
}

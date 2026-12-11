package com.aliazizdbab.cycleopstimer.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.aliazizdbab.cycleopstimer.CycleOpsApplication
import com.aliazizdbab.cycleopstimer.MainActivity
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.data.AppPreferencesRepository
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.PersistedTimerSnapshot
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import com.aliazizdbab.cycleopstimer.model.TimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "cycle_ops_active_timer"
        const val CHANNEL_ID_ALERTS = "cycle_ops_phase_alerts"
        const val NOTIFICATION_ID = 1001
        const val ALERT_NOTIFICATION_ID = 1002
        private const val ALARM_REQUEST_CODE = 2001

        const val ACTION_START = "com.aliazizdbab.cycleopstimer.action.START"
        const val ACTION_PAUSE = "com.aliazizdbab.cycleopstimer.action.PAUSE"
        const val ACTION_RESUME = "com.aliazizdbab.cycleopstimer.action.RESUME"
        const val ACTION_RESET = "com.aliazizdbab.cycleopstimer.action.RESET"
        const val ACTION_STOP = "com.aliazizdbab.cycleopstimer.action.STOP"
        const val ACTION_NEXT_PHASE = "com.aliazizdbab.cycleopstimer.action.NEXT_PHASE"
        const val ACTION_PREV_PHASE = "com.aliazizdbab.cycleopstimer.action.PREV_PHASE"
        const val ACTION_SET_REMAINING = "com.aliazizdbab.cycleopstimer.action.SET_REMAINING"
        const val ACTION_LOAD_PRESET = "com.aliazizdbab.cycleopstimer.action.LOAD_PRESET"
        const val ACTION_SYNC_PRESET = "com.aliazizdbab.cycleopstimer.action.SYNC_PRESET"
        const val ACTION_RESTORE = "com.aliazizdbab.cycleopstimer.action.RESTORE"
        const val ACTION_ALARM_WAKEUP = "com.aliazizdbab.cycleopstimer.action.ALARM_WAKEUP"

        const val EXTRA_PRESET_ID = "extra_preset_id"
        const val EXTRA_REMAINING_MILLIS = "extra_remaining_millis"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var repository: AppPreferencesRepository
    private lateinit var controller: TimerServiceController
    private lateinit var alertManager: TimerAlertManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var alarmManager: AlarmManager
    private lateinit var powerManager: PowerManager

    private var tickerJob: Job? = null
    private var phaseEndElapsedRealtimeMs: Long = 0L
    private var lastNotificationSeconds: Long = -1L
    private var lastCountdownBeepSecond: Int = -1
    private var isInForeground: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val app = application as CycleOpsApplication
        repository = app.repository
        controller = app.timerController
        alertManager = app.alertManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val presetId = intent?.getStringExtra(EXTRA_PRESET_ID)
        val remainingMillisExtra = intent?.getLongExtra(EXTRA_REMAINING_MILLIS, -1L) ?: -1L

        // Ensure foreground promotion happens immediately on foreground-started commands
        if (action == ACTION_START || action == ACTION_RESUME || action == ACTION_RESTORE || action == ACTION_ALARM_WAKEUP || action == null) {
            promoteToForeground(controller.timerState.value)
        }

        serviceScope.launch {
            when (action) {
                ACTION_START -> handleStart(presetId)
                ACTION_PAUSE -> handlePause()
                ACTION_RESUME -> handleResume()
                ACTION_RESET -> handleReset()
                ACTION_STOP -> handleStop()
                ACTION_NEXT_PHASE -> handleNextPhase()
                ACTION_PREV_PHASE -> handlePrevPhase()
                ACTION_SET_REMAINING -> handleSetRemaining(remainingMillisExtra)
                ACTION_LOAD_PRESET -> handleLoadPreset(presetId)
                ACTION_SYNC_PRESET -> handleSyncPreset(presetId)
                ACTION_ALARM_WAKEUP -> handleAlarmWakeup()
                ACTION_RESTORE, null -> handleRestore()
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        cancelExactPhaseAlarm()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun handleStart(presetId: String?) {
        val current = controller.timerState.value
        val preset = resolvePreset(presetId)
        val initial = if (current.status == TimerRunStatus.IDLE && current.preset.id == preset.id) {
            current.copy(status = TimerRunStatus.RUNNING)
        } else {
            TimerMath.initialState(preset).copy(status = TimerRunStatus.RUNNING)
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        phaseEndElapsedRealtimeMs = nowElapsed + initial.remainingMillis
        lastCountdownBeepSecond = -1
        lastNotificationSeconds = -1L

        controller.publishState(initial)
        promoteToForeground(initial)
        persistSnapshot(initial)
        scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
        startTickerLoop()

        // Announce starting phase via TTS (optional voice cue) without triggering alarm siren on initial start
        val settings = repository.getSettings()
        val alerts = TimerMath.resolveAlerts(preset, settings)
        val startPhase = initial.currentPhase
        if (alerts.ttsEnabled && startPhase != null) {
            alertManager.triggerPhaseTransitionAlert(
                spokenText = startPhase.name,
                config = alerts.copy(soundEnabled = false, vibrationEnabled = false)
            )
        }
    }

    private suspend fun handlePause() {
        val current = controller.timerState.value
        if (current.status != TimerRunStatus.RUNNING) return

        tickerJob?.cancel()
        cancelExactPhaseAlarm()
        alertManager.cancelActiveAlert()

        val remaining = (phaseEndElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val paused = current.copy(
            remainingMillis = remaining,
            status = TimerRunStatus.PAUSED
        )
        controller.publishState(paused)
        persistSnapshot(paused)
        promoteToForeground(paused)
    }

    private suspend fun handleResume() {
        val current = controller.timerState.value
        if (current.status != TimerRunStatus.PAUSED) {
            if (current.status == TimerRunStatus.IDLE || current.status == TimerRunStatus.COMPLETED) {
                handleStart(current.preset.id)
            }
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        phaseEndElapsedRealtimeMs = nowElapsed + current.remainingMillis
        lastCountdownBeepSecond = -1
        lastNotificationSeconds = -1L

        val resumed = current.copy(status = TimerRunStatus.RUNNING)
        controller.publishState(resumed)
        promoteToForeground(resumed)
        persistSnapshot(resumed)
        scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
        startTickerLoop()
    }

    private suspend fun handleReset() {
        tickerJob?.cancel()
        cancelExactPhaseAlarm()
        alertManager.cancelActiveAlert()

        val current = controller.timerState.value
        val fresh = TimerMath.initialState(current.preset)
        controller.publishState(fresh)
        repository.saveTimerSnapshot(null)
        stopForegroundAndSelf()
    }

    private suspend fun handleStop() {
        handleReset()
    }

    private suspend fun handleNextPhase() {
        val current = controller.timerState.value
        val result = TimerMath.skipToNextPhase(current)
        if (result.completed) {
            completeTimerRun(result.state)
            return
        }
        applyPhaseSwitch(result.state, triggerAlerts = result.state.status == TimerRunStatus.RUNNING)
    }

    private suspend fun handlePrevPhase() {
        val current = controller.timerState.value
        val prev = TimerMath.skipToPreviousPhase(current)
        applyPhaseSwitch(prev, triggerAlerts = false)
    }

    private suspend fun handleSetRemaining(requestedMillis: Long) {
        if (requestedMillis < 0L) return
        val current = controller.timerState.value
        val maxMillis = current.phaseDurationMillis.coerceAtLeast(1_000L)
        val clamped = requestedMillis.coerceIn(1_000L, maxMillis)
        val updated = current.copy(remainingMillis = clamped)

        lastCountdownBeepSecond = -1
        lastNotificationSeconds = -1L
        controller.publishState(updated)

        if (updated.status == TimerRunStatus.RUNNING) {
            phaseEndElapsedRealtimeMs = SystemClock.elapsedRealtime() + clamped
            persistSnapshot(updated)
            scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
            notificationManager.notify(NOTIFICATION_ID, buildNotification(updated))
        } else if (updated.status == TimerRunStatus.PAUSED) {
            persistSnapshot(updated)
            notificationManager.notify(NOTIFICATION_ID, buildNotification(updated))
        }
    }

    private suspend fun handleLoadPreset(presetId: String?) {
        tickerJob?.cancel()
        cancelExactPhaseAlarm()
        alertManager.cancelActiveAlert()
        val preset = resolvePreset(presetId)
        val fresh = TimerMath.initialState(preset)
        controller.publishState(fresh)
        repository.saveTimerSnapshot(null)
        stopForegroundAndSelf()
    }

    private suspend fun handleSyncPreset(presetId: String?) {
        val updated = resolvePreset(presetId)
        val current = controller.timerState.value
        if (current.preset.id == updated.id) {
            val safeIdx = current.currentPhaseIndex.coerceIn(0, (updated.phases.size - 1).coerceAtLeast(0))
            val synced = current.copy(preset = updated, currentPhaseIndex = safeIdx)
            controller.publishState(synced)
            if (isInForeground) {
                notificationManager.notify(NOTIFICATION_ID, buildNotification(synced))
            }
        }
    }

    private suspend fun handleAlarmWakeup() {
        acquireTransitionWakeLock()
        val current = controller.timerState.value
        if (current.status != TimerRunStatus.RUNNING) {
            handleRestore()
            return
        }
        checkAndProcessTick()
    }

    private suspend fun handleRestore() {
        val snapshot = repository.loadTimerSnapshot()
        if (snapshot == null) {
            stopForegroundAndSelf()
            return
        }
        val presets = repository.getPresets()
        val preset = presets.firstOrNull { it.id == snapshot.presetId } ?: repository.getSelectedPreset()
        val safeIdx = snapshot.currentPhaseIndex.coerceIn(0, (preset.phases.size - 1).coerceAtLeast(0))
        val phaseDur = preset.phases.getOrNull(safeIdx)?.durationMillis ?: 0L

        when (snapshot.statusName) {
            TimerRunStatus.RUNNING.name -> {
                val nowElapsed = SystemClock.elapsedRealtime()
                val nowWall = System.currentTimeMillis()
                // Use elapsedRealtime if device didn't reboot, else fall back to wallClock
                val remaining = if (snapshot.phaseEndElapsedRealtimeMs > 0L &&
                    kotlin.math.abs((snapshot.phaseEndElapsedRealtimeMs - nowElapsed) - (snapshot.phaseEndWallClockMs - nowWall)) < 120_000L
                ) {
                    snapshot.phaseEndElapsedRealtimeMs - nowElapsed
                } else {
                    snapshot.phaseEndWallClockMs - nowWall
                }

                if (remaining > 0L) {
                    val restored = TimerState(
                        preset = preset,
                        currentPhaseIndex = safeIdx,
                        currentCycle = snapshot.currentCycle.coerceAtLeast(1),
                        remainingMillis = remaining.coerceAtMost(phaseDur),
                        phaseDurationMillis = phaseDur,
                        status = TimerRunStatus.RUNNING
                    )
                    phaseEndElapsedRealtimeMs = nowElapsed + restored.remainingMillis
                    controller.publishState(restored)
                    promoteToForeground(restored)
                    scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
                    startTickerLoop()
                } else {
                    val overdue = (-remaining).coerceAtLeast(0L)
                    val advance = TimerMath.advancePastPhaseBoundary(
                        preset = preset,
                        currentPhaseIndex = safeIdx,
                        currentCycle = snapshot.currentCycle.coerceAtLeast(1),
                        overdueMillis = overdue
                    )
                    if (advance.completed) {
                        completeTimerRun(advance.state)
                    } else {
                        phaseEndElapsedRealtimeMs = nowElapsed + advance.state.remainingMillis
                        controller.publishState(advance.state)
                        promoteToForeground(advance.state)
                        persistSnapshot(advance.state)
                        scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
                        startTickerLoop()
                        fireTransitionAlerts(advance.state)
                    }
                }
            }
            TimerRunStatus.PAUSED.name -> {
                val paused = TimerState(
                    preset = preset,
                    currentPhaseIndex = safeIdx,
                    currentCycle = snapshot.currentCycle.coerceAtLeast(1),
                    remainingMillis = snapshot.remainingMillisWhenPaused.coerceIn(0L, phaseDur),
                    phaseDurationMillis = phaseDur,
                    status = TimerRunStatus.PAUSED
                )
                controller.publishState(paused)
                promoteToForeground(paused)
            }
            else -> {
                stopForegroundAndSelf()
            }
        }
    }

    private suspend fun applyPhaseSwitch(nextState: TimerState, triggerAlerts: Boolean) {
        lastCountdownBeepSecond = -1
        lastNotificationSeconds = -1L
        controller.publishState(nextState)

        if (nextState.status == TimerRunStatus.RUNNING) {
            phaseEndElapsedRealtimeMs = SystemClock.elapsedRealtime() + nextState.remainingMillis
            persistSnapshot(nextState)
            scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
            promoteToForeground(nextState)
            startTickerLoop()
            if (triggerAlerts) {
                fireTransitionAlerts(nextState)
            }
        } else if (nextState.status == TimerRunStatus.PAUSED) {
            tickerJob?.cancel()
            cancelExactPhaseAlarm()
            persistSnapshot(nextState)
            promoteToForeground(nextState)
        } else {
            tickerJob?.cancel()
            cancelExactPhaseAlarm()
            repository.saveTimerSnapshot(null)
            stopForegroundAndSelf()
        }
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                checkAndProcessTick()
                delay(200L)
            }
        }
    }

    private suspend fun checkAndProcessTick() {
        val current = controller.timerState.value
        if (current.status != TimerRunStatus.RUNNING) {
            tickerJob?.cancel()
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val remaining = phaseEndElapsedRealtimeMs - nowElapsed

        if (remaining <= 0L) {
            acquireTransitionWakeLock()
            val overdue = (-remaining).coerceAtLeast(0L)
            val advance = TimerMath.advancePastPhaseBoundary(
                preset = current.preset,
                currentPhaseIndex = current.currentPhaseIndex,
                currentCycle = current.currentCycle,
                overdueMillis = overdue
            )
            if (advance.completed) {
                completeTimerRun(advance.state)
            } else {
                phaseEndElapsedRealtimeMs = nowElapsed + advance.state.remainingMillis
                lastCountdownBeepSecond = -1
                lastNotificationSeconds = -1L
                controller.publishState(advance.state)
                persistSnapshot(advance.state)
                scheduleExactPhaseAlarm(phaseEndElapsedRealtimeMs)
                notificationManager.notify(NOTIFICATION_ID, buildNotification(advance.state))
                fireTransitionAlerts(advance.state)
            }
        } else {
            val updated = current.copy(remainingMillis = remaining)
            controller.publishState(updated)

            val wholeSeconds = (remaining + 999L) / 1000L
            if (wholeSeconds != lastNotificationSeconds) {
                lastNotificationSeconds = wholeSeconds
                notificationManager.notify(NOTIFICATION_ID, buildNotification(updated))

                // 5-second countdown warning pips
                if (wholeSeconds in 1L..5L && wholeSeconds.toInt() != lastCountdownBeepSecond) {
                    lastCountdownBeepSecond = wholeSeconds.toInt()
                    val settings = repository.getSettings()
                    val alerts = TimerMath.resolveAlerts(updated.preset, settings)
                    if (alerts.countdownBeepEnabled) {
                        alertManager.playCountdownBeep(wholeSeconds.toInt(), alerts)
                    }
                }
            }
        }
    }

    private suspend fun completeTimerRun(completedState: TimerState) {
        tickerJob?.cancel()
        cancelExactPhaseAlarm()
        acquireTransitionWakeLock()
        controller.publishState(completedState)
        repository.saveTimerSnapshot(null)

        val settings = repository.getSettings()
        val alerts = TimerMath.resolveAlerts(completedState.preset, settings)
        postPhaseAlertNotification(
            title = getString(R.string.notification_completed_title),
            body = completedState.preset.name,
            accentColor = (completedState.currentPhase?.colorTag?.argbHex ?: 0xFF22C55EL).toInt()
        )
        alertManager.triggerPhaseTransitionAlert(
            spokenText = getString(R.string.timer_completed_tts),
            config = alerts
        )
        stopForegroundAndSelf()
    }

    private suspend fun fireTransitionAlerts(newState: TimerState) {
        val phase = newState.currentPhase ?: return
        val settings = repository.getSettings()
        val alerts = TimerMath.resolveAlerts(newState.preset, settings)
        val cycleLabel = if (newState.preset.isInfiniteLoop) {
            getString(R.string.cycle_infinite, newState.currentCycle)
        } else {
            getString(R.string.cycle_fixed, newState.currentCycle, newState.preset.targetCycles)
        }
        postPhaseAlertNotification(
            title = getString(R.string.notification_phase_started_title, phase.name),
            body = "${newState.preset.name} · $cycleLabel · ${TimerMath.formatDurationSeconds(phase.durationSeconds)}",
            accentColor = phase.colorTag.argbHex.toInt()
        )
        alertManager.triggerPhaseTransitionAlert(
            spokenText = phase.name,
            config = alerts
        )
    }

    private suspend fun resolvePreset(presetId: String?): TimerPreset {
        val presets = repository.getPresets()
        return presets.firstOrNull { it.id == presetId } ?: repository.getSelectedPreset()
    }

    private suspend fun persistSnapshot(state: TimerState) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val remaining = if (state.status == TimerRunStatus.RUNNING) {
            (phaseEndElapsedRealtimeMs - nowElapsed).coerceAtLeast(0L)
        } else {
            state.remainingMillis
        }
        repository.saveTimerSnapshot(
            PersistedTimerSnapshot(
                presetId = state.preset.id,
                currentPhaseIndex = state.currentPhaseIndex,
                currentCycle = state.currentCycle,
                statusName = state.status.name,
                remainingMillisWhenPaused = remaining,
                phaseEndElapsedRealtimeMs = if (state.status == TimerRunStatus.RUNNING) phaseEndElapsedRealtimeMs else 0L,
                phaseEndWallClockMs = if (state.status == TimerRunStatus.RUNNING) nowWall + remaining else 0L
            )
        )
    }

    private fun scheduleExactPhaseAlarm(triggerAtElapsedRealtimeMs: Long) {
        val pi = createAlarmPendingIntent()
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedRealtimeMs,
                    pi
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedRealtimeMs,
                    pi
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsedRealtimeMs,
                pi
            )
        }
    }

    private fun cancelExactPhaseAlarm() {
        alarmManager.cancel(createAlarmPendingIntent())
    }

    private fun createAlarmPendingIntent(): PendingIntent {
        val intent = Intent(this, PhaseTransitionReceiver::class.java).apply {
            action = ACTION_ALARM_WAKEUP
        }
        return PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun acquireTransitionWakeLock() {
        runCatching {
            val wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "CycleOpsTimer::PhaseTransitionWakeLock"
            )
            wakeLock.setReferenceCounted(false)
            wakeLock.acquire(10_000L)
        }
    }

    private fun promoteToForeground(state: TimerState) {
        val notification = buildNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isInForeground = true
    }

    private fun stopForegroundAndSelf() {
        isInForeground = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val ongoingChannel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(ongoingChannel)

        // High-importance heads-up alert channel for phase transitions (banner + lockscreen + wearables;
        // sound & vibration are played loudly on USAGE_ALARM by TimerAlertManager to prevent audio collision)
        val alertChannel = NotificationChannel(
            CHANNEL_ID_ALERTS,
            getString(R.string.notification_alert_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.notification_alert_channel_desc)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(alertChannel)
    }

    private fun postPhaseAlertNotification(title: String, body: String, accentColor: Int) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            105,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alertNotif = NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setColor(accentColor)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(8_000L)
            .setContentIntent(pi)
            .build()
        notificationManager.notify(ALERT_NOTIFICATION_ID, alertNotif)
    }

    private fun buildNotification(state: TimerState): Notification {
        val phase = state.currentPhase
        val phaseName = phase?.name ?: state.preset.name
        val formattedTime = TimerMath.formatCountdown(state.remainingMillis)
        val cycleLabel = if (state.preset.isInfiniteLoop) {
            getString(R.string.cycle_infinite, state.currentCycle)
        } else {
            getString(R.string.cycle_fixed, state.currentCycle, state.preset.targetCycles)
        }

        val title = if (state.status == TimerRunStatus.PAUSED) {
            getString(R.string.notification_title_paused, formattedTime)
        } else {
            getString(R.string.notification_title_running, formattedTime, phaseName)
        }

        val contentText = getString(R.string.notification_text_cycle, state.preset.name, cycleLabel)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (state.status == TimerRunStatus.PAUSED) {
            NotificationCompat.Action.Builder(
                0,
                getString(R.string.notification_action_resume),
                serviceActionIntent(ACTION_RESUME, 101)
            ).build()
        } else {
            NotificationCompat.Action.Builder(
                0,
                getString(R.string.notification_action_pause),
                serviceActionIntent(ACTION_PAUSE, 102)
            ).build()
        }

        val nextAction = NotificationCompat.Action.Builder(
            0,
            getString(R.string.notification_action_next),
            serviceActionIntent(ACTION_NEXT_PHASE, 103)
        ).build()

        val stopAction = NotificationCompat.Action.Builder(
            0,
            getString(R.string.notification_action_stop),
            serviceActionIntent(ACTION_STOP, 104)
        ).build()

        val accentColor = (phase?.colorTag?.argbHex ?: 0xFF22C55EL).toInt()

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(phaseName)
            .setColor(accentColor)
            .setColorized(true)
            .setOngoing(state.status == TimerRunStatus.RUNNING || state.status == TimerRunStatus.PAUSED)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPendingIntent)
            .addAction(toggleAction)
            .addAction(nextAction)
            .addAction(stopAction)
            .build()
    }

    private fun serviceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, TimerForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

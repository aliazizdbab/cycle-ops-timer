package com.aliazizdbab.cycleopstimer.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.AlarmTone
import com.aliazizdbab.cycleopstimer.model.EffectiveAlertConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.sin

class TimerAlertManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var ttsReady = false
    private var tts: TextToSpeech? = null
    private var activeAlertJob: Job? = null
    private var activeRingtone: Ringtone? = null
    private var activeAudioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null

    private val alarmAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val ttsAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                tts?.setAudioAttributes(ttsAudioAttributes)
            }
        }
    }

    fun triggerPhaseTransitionAlert(
        spokenText: String,
        config: EffectiveAlertConfig
    ) {
        cancelActiveAlert()
        if (!config.soundEnabled && !config.vibrationEnabled && !config.ttsEnabled) return

        activeAlertJob = scope.launch {
            val gotFocus = if (config.soundEnabled || config.ttsEnabled) requestAlarmFocus() else false
            try {
                if (config.vibrationEnabled) {
                    vibrateStrong()
                }
                if (config.soundEnabled) {
                    playAlarmSound(config.alarmTone)
                }
                if (config.ttsEnabled && spokenText.isNotBlank()) {
                    if (config.soundEnabled) {
                        delay(150L)
                    }
                    speakPhaseName(spokenText)
                }
            } catch (_: CancellationException) {
                stopPlaybackResources()
            } finally {
                if (gotFocus) {
                    abandonAlarmFocus()
                }
            }
        }
    }

    fun playCountdownBeep(secondsRemaining: Int) {
        scope.launch {
            val freqHz = if (secondsRemaining <= 1) 1320.0 else 880.0
            val durationMs = if (secondsRemaining <= 1) 140 else 85
            playSynthesizedWave(
                sampleRate = 22050,
                samples = generateToneSamples(
                    sampleRate = 22050,
                    segments = listOf(ToneSegment(freqHz, durationMs, 0.85))
                )
            )
        }
    }

    fun cancelActiveAlert() {
        activeAlertJob?.cancel()
        activeAlertJob = null
        stopPlaybackResources()
    }

    fun shutdown() {
        cancelActiveAlert()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }

    private fun stopPlaybackResources() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        runCatching {
            activeAudioTrack?.pause()
            activeAudioTrack?.flush()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
        runCatching { tts?.stop() }
        abandonAlarmFocus()
    }

    private suspend fun playAlarmSound(tone: AlarmTone) {
        when (tone) {
            AlarmTone.SYSTEM_ALARM -> playSystemAlarmRingtone()
            AlarmTone.INDUSTRIAL_SIREN -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateIndustrialSirenSamples(22050)
            )
            AlarmTone.DUAL_BEEP -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateToneSamples(
                    sampleRate = 22050,
                    segments = listOf(
                        ToneSegment(1180.0, 220, 0.95),
                        ToneSegment(0.0, 90, 0.0),
                        ToneSegment(1180.0, 220, 0.95),
                        ToneSegment(0.0, 90, 0.0),
                        ToneSegment(1480.0, 360, 0.98)
                    )
                )
            )
            AlarmTone.HORN_PULSE -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateHornPulseSamples(22050)
            )
        }
    }

    private suspend fun playSystemAlarmRingtone() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
        ringtone.audioAttributes = alarmAudioAttributes
        activeRingtone = ringtone
        try {
            withContext(Dispatchers.Main) {
                ringtone.play()
            }
            delay(1900L)
        } finally {
            runCatching { ringtone.stop() }
            if (activeRingtone === ringtone) activeRingtone = null
        }
    }

    private suspend fun playSynthesizedWave(sampleRate: Int, samples: ShortArray) {
        if (samples.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val byteLen = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(alarmAudioAttributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, byteLen))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        activeAudioTrack = track
        try {
            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = (samples.size * 1000L) / sampleRate
            delay(durationMs + 60L)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (activeAudioTrack === track) activeAudioTrack = null
        }
    }

    private suspend fun speakPhaseName(rawName: String) {
        val engine = tts ?: return
        if (!ttsReady) return

        val sanitized = TimerMath.sanitizeForTts(rawName)
        if (sanitized.isBlank()) return

        val detectedLocale = TimerMath.detectTtsLocale(sanitized)
        val avail = engine.isLanguageAvailable(detectedLocale)
        if (avail >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = detectedLocale
        } else if (detectedLocale.language == "ar") {
            val fallbackAr = Locale.forLanguageTag("ar-SA")
            if (engine.isLanguageAvailable(fallbackAr) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = fallbackAr
            }
        } else {
            engine.language = Locale.US
        }

        engine.setAudioAttributes(ttsAudioAttributes)
        engine.setSpeechRate(0.95f)

        val utteranceId = UUID.randomUUID().toString()
        suspendCancellableCoroutine { cont ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }
            })

            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            val result = engine.speak(sanitized, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(Unit)
            }
            cont.invokeOnCancellation {
                runCatching { engine.stop() }
            }
        }
    }

    private fun vibrateStrong() {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return

        val timings = longArrayOf(0L, 380L, 120L, 380L, 120L, 480L)
        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            VibrationEffect.createWaveform(timings, -1)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, alarmAudioAttributes)
        }
    }

    private fun requestAlarmFocus(): Boolean {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(alarmAudioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAlarmFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private data class ToneSegment(val freqHz: Double, val durationMs: Int, val gain: Double)

    private fun generateToneSamples(sampleRate: Int, segments: List<ToneSegment>): ShortArray {
        val totalSamples = segments.sumOf { (sampleRate * it.durationMs) / 1000 }
        val buffer = ShortArray(totalSamples)
        var offset = 0
        for (seg in segments) {
            val count = (sampleRate * seg.durationMs) / 1000
            val fadeLen = minOf(count / 10, 150)
            for (i in 0 until count) {
                val sample = if (seg.freqHz <= 0.0) {
                    0.0
                } else {
                    val env = when {
                        i < fadeLen -> i.toDouble() / fadeLen.coerceAtLeast(1)
                        i > count - fadeLen -> (count - i).toDouble() / fadeLen.coerceAtLeast(1)
                        else -> 1.0
                    }
                    val t = i.toDouble() / sampleRate
                    val fundamental = sin(2.0 * PI * seg.freqHz * t)
                    val harmonic = 0.25 * sin(2.0 * PI * seg.freqHz * 2.0 * t)
                    ((fundamental + harmonic) / 1.25) * seg.gain * env
                }
                buffer[offset + i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            offset += count
        }
        return buffer
    }

    private fun generateIndustrialSirenSamples(sampleRate: Int): ShortArray {
        // Two crisp rising industrial siren sweeps (~1.4s total)
        val sweepMs = 580
        val gapMs = 140
        val sweepSamples = (sampleRate * sweepMs) / 1000
        val gapSamples = (sampleRate * gapMs) / 1000
        val total = sweepSamples * 2 + gapSamples
        val out = ShortArray(total)
        val fadeLen = 220

        fun writeSweep(startOffset: Int) {
            var phase = 0.0
            for (i in 0 until sweepSamples) {
                val progress = i.toDouble() / sweepSamples
                val freq = 660.0 + (740.0 * progress)
                phase += (2.0 * PI * freq) / sampleRate
                val env = when {
                    i < fadeLen -> i.toDouble() / fadeLen
                    i > sweepSamples - fadeLen -> (sweepSamples - i).toDouble() / fadeLen
                    else -> 1.0
                }
                val raw = (sin(phase) + 0.3 * sin(phase * 2.0)) / 1.3
                out[startOffset + i] = (raw * 0.96 * env * Short.MAX_VALUE).toInt().toShort()
            }
        }

        writeSweep(0)
        writeSweep(sweepSamples + gapSamples)
        return out
    }

    private fun generateHornPulseSamples(sampleRate: Int): ShortArray {
        // Deep brassy dual-frequency rig horn pulse (440 Hz + 554 Hz major third)
        val pulseMs = 460
        val gapMs = 160
        val pulseSamples = (sampleRate * pulseMs) / 1000
        val gapSamples = (sampleRate * gapMs) / 1000
        val total = pulseSamples * 2 + gapSamples
        val out = ShortArray(total)
        val fadeLen = 180

        fun writePulse(startOffset: Int) {
            for (i in 0 until pulseSamples) {
                val t = i.toDouble() / sampleRate
                val env = when {
                    i < fadeLen -> i.toDouble() / fadeLen
                    i > pulseSamples - fadeLen -> (pulseSamples - i).toDouble() / fadeLen
                    else -> 1.0
                }
                val wave = (
                    0.50 * sin(2.0 * PI * 440.0 * t) +
                        0.35 * sin(2.0 * PI * 554.37 * t) +
                        0.15 * sin(2.0 * PI * 880.0 * t)
                    )
                out[startOffset + i] = (wave * 0.96 * env * Short.MAX_VALUE).toInt().toShort()
            }
        }

        writePulse(0)
        writePulse(pulseSamples + gapSamples)
        return out
    }
}

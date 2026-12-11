package com.aliazizdbab.cycleopstimer.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

class TimerAlertManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsInitDeferred: CompletableDeferred<Boolean> = CompletableDeferred()

    private var activeAlertJob: Job? = null
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeEnhancer: LoudnessEnhancer? = null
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

    fun reinitializeTtsIfNeeded() {
        if (!_isTtsReady.value) {
            initTts()
        }
    }

    private fun initTts() {
        val deferred = CompletableDeferred<Boolean>()
        ttsInitDeferred = deferred
        scope.launch(Dispatchers.Main) {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = TextToSpeech(context.applicationContext) { status ->
                val ready = (status == TextToSpeech.SUCCESS)
                _isTtsReady.value = ready
                if (ready) {
                    tts?.setAudioAttributes(ttsAudioAttributes)
                }
                if (!deferred.isCompleted) {
                    deferred.complete(ready)
                }
            }
        }
    }

    private suspend fun awaitTtsReady(): Boolean {
        if (_isTtsReady.value && tts != null) return true
        if (ttsInitDeferred.isCompleted && !_isTtsReady.value) {
            initTts()
        }
        return withTimeoutOrNull(3_000L) { ttsInitDeferred.await() } == true
    }

    fun triggerPhaseTransitionAlert(
        spokenText: String,
        config: EffectiveAlertConfig
    ) {
        cancelActiveAlert()
        if (!config.soundEnabled && !config.vibrationEnabled && !config.ttsEnabled) return

        activeAlertJob = scope.launch {
            val needsAudio = config.soundEnabled || (config.ttsEnabled && spokenText.isNotBlank())
            val previousAlarmVolume = if (needsAudio && config.overrideAlarmVolume) {
                boostAlarmStreamVolume(config.alertVolumePercent)
            } else {
                null
            }
            val gotFocus = if (needsAudio) requestAlarmFocus() else false

            try {
                if (config.vibrationEnabled) {
                    vibrateStrong()
                }
                if (config.soundEnabled) {
                    playAlarmSound(config.alarmTone, config.customRingtoneUri)
                }
                if (config.ttsEnabled && spokenText.isNotBlank()) {
                    if (config.soundEnabled) {
                        delay(180L)
                    }
                    speakPhaseName(spokenText)
                }
            } catch (_: CancellationException) {
                stopPlaybackResources()
            } finally {
                if (gotFocus) {
                    abandonAlarmFocus()
                }
                if (previousAlarmVolume != null) {
                    restoreAlarmStreamVolume(previousAlarmVolume)
                }
            }
        }
    }

    fun playCountdownBeep(secondsRemaining: Int, config: EffectiveAlertConfig) {
        scope.launch {
            val prevVol = if (config.overrideAlarmVolume) {
                boostAlarmStreamVolume(config.alertVolumePercent)
            } else {
                null
            }
            try {
                val freqHz = if (secondsRemaining <= 1) 1420.0 else 960.0
                val durationMs = if (secondsRemaining <= 1) 180 else 110
                playSynthesizedWave(
                    sampleRate = 22050,
                    samples = generateLoudToneSamples(
                        sampleRate = 22050,
                        segments = listOf(ToneSegment(freqHz, durationMs, 1.0))
                    ),
                    boostGainMb = 800
                )
            } finally {
                if (prevVol != null) {
                    restoreAlarmStreamVolume(prevVol)
                }
            }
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
        _isTtsReady.value = false
    }

    private fun boostAlarmStreamVolume(targetPercent: Int): Int? {
        return runCatching {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
            val clampedPct = targetPercent.coerceIn(10, 100)
            val desired = ((max * clampedPct) / 100f).roundToInt().coerceIn(1, max)
            if (current != desired) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, desired, 0)
                current
            } else {
                null
            }
        }.getOrNull()
    }

    private fun restoreAlarmStreamVolume(previousVolume: Int) {
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previousVolume, 0)
        }
    }

    private fun stopPlaybackResources() {
        runCatching { activeEnhancer?.release() }
        activeEnhancer = null
        runCatching {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        }
        activeMediaPlayer = null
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

    private suspend fun playAlarmSound(tone: AlarmTone, customUriString: String?) {
        when (tone) {
            AlarmTone.SYSTEM_ALARM -> {
                val uri = resolvePhoneUri(
                    RingtoneManager.TYPE_ALARM,
                    RingtoneManager.TYPE_RINGTONE,
                    RingtoneManager.TYPE_NOTIFICATION
                )
                if (uri == null || !playUriWithMediaPlayer(uri, maxDurationMs = 2600L)) {
                    playSynthesizedWave(22050, generateIndustrialSirenSamples(22050), boostGainMb = 900)
                }
            }
            AlarmTone.SYSTEM_NOTIFICATION -> {
                val uri = resolvePhoneUri(
                    RingtoneManager.TYPE_NOTIFICATION,
                    RingtoneManager.TYPE_ALARM
                )
                if (uri == null || !playUriWithMediaPlayer(uri, maxDurationMs = 2600L)) {
                    playSynthesizedWave(22050, generateIndustrialSirenSamples(22050), boostGainMb = 900)
                }
            }
            AlarmTone.CUSTOM_RINGTONE -> {
                val customUri = customUriString?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                val uri = customUri ?: resolvePhoneUri(
                    RingtoneManager.TYPE_ALARM,
                    RingtoneManager.TYPE_NOTIFICATION
                )
                if (uri == null || !playUriWithMediaPlayer(uri, maxDurationMs = 2800L)) {
                    playSynthesizedWave(22050, generateIndustrialSirenSamples(22050), boostGainMb = 900)
                }
            }
            AlarmTone.INDUSTRIAL_SIREN -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateIndustrialSirenSamples(22050),
                boostGainMb = 900
            )
            AlarmTone.DUAL_BEEP -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateLoudToneSamples(
                    sampleRate = 22050,
                    segments = listOf(
                        ToneSegment(1180.0, 260, 1.0),
                        ToneSegment(0.0, 90, 0.0),
                        ToneSegment(1180.0, 260, 1.0),
                        ToneSegment(0.0, 90, 0.0),
                        ToneSegment(1520.0, 420, 1.0)
                    )
                ),
                boostGainMb = 900
            )
            AlarmTone.HORN_PULSE -> playSynthesizedWave(
                sampleRate = 22050,
                samples = generateHornPulseSamples(22050),
                boostGainMb = 900
            )
        }
    }

    private fun resolvePhoneUri(vararg types: Int): Uri? {
        for (type in types) {
            val actual = runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, type) }.getOrNull()
            if (actual != null) return actual
            val fallback = runCatching { RingtoneManager.getDefaultUri(type) }.getOrNull()
            if (fallback != null) return fallback
        }
        return null
    }

    private suspend fun playUriWithMediaPlayer(
        uri: Uri,
        maxDurationMs: Long,
        enhancerGainMb: Int = 600
    ): Boolean {
        val player = MediaPlayer()
        activeMediaPlayer = player
        return try {
            val completed = CompletableDeferred<Unit>()
            player.setAudioAttributes(alarmAudioAttributes)
            player.setDataSource(context, uri)
            player.isLooping = false
            player.setVolume(1.0f, 1.0f)
            player.setOnCompletionListener {
                if (!completed.isCompleted) completed.complete(Unit)
            }
            player.setOnErrorListener { _, _, _ ->
                if (!completed.isCompleted) completed.complete(Unit)
                true
            }
            player.prepare()

            if (enhancerGainMb > 0) {
                runCatching {
                    val enhancer = LoudnessEnhancer(player.audioSessionId)
                    enhancer.setTargetGain(enhancerGainMb)
                    enhancer.enabled = true
                    activeEnhancer = enhancer
                }
            }

            player.start()
            withTimeoutOrNull(maxDurationMs) {
                completed.await()
            }
            true
        } catch (_: Exception) {
            // Fallback to Ringtone API if MediaPlayer fails on a provider-protected URI
            playUriWithRingtoneFallback(uri, maxDurationMs)
        } finally {
            runCatching { activeEnhancer?.release() }
            activeEnhancer = null
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            if (activeMediaPlayer === player) activeMediaPlayer = null
        }
    }

    private suspend fun playUriWithRingtoneFallback(uri: Uri, maxDurationMs: Long): Boolean {
        return try {
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return false
            ringtone.audioAttributes = alarmAudioAttributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.volume = 1.0f
                ringtone.isLooping = false
            }
            activeRingtone = ringtone
            try {
                withContext(Dispatchers.Main) {
                    ringtone.play()
                }
                delay(maxDurationMs)
                true
            } finally {
                runCatching { ringtone.stop() }
                if (activeRingtone === ringtone) activeRingtone = null
            }
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun playSynthesizedWave(
        sampleRate: Int,
        samples: ShortArray,
        boostGainMb: Int = 800
    ) {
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
            track.setVolume(AudioTrack.getMaxVolume())
            runCatching {
                val enhancer = LoudnessEnhancer(track.audioSessionId)
                enhancer.setTargetGain(boostGainMb)
                enhancer.enabled = true
                activeEnhancer = enhancer
            }
            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = (samples.size * 1000L) / sampleRate
            delay(durationMs + 70L)
        } finally {
            runCatching { activeEnhancer?.release() }
            activeEnhancer = null
            runCatching {
                track.stop()
                track.release()
            }
            if (activeAudioTrack === track) activeAudioTrack = null
        }
    }

    private suspend fun speakPhaseName(rawName: String) {
        if (!awaitTtsReady()) return
        val engine = tts ?: return

        val sanitized = TimerMath.sanitizeForTts(rawName)
        if (sanitized.isBlank()) return

        val detectedLocale = TimerMath.detectTtsLocale(sanitized)
        selectBestTtsLocale(engine, detectedLocale)

        engine.setAudioAttributes(ttsAudioAttributes)
        engine.setSpeechRate(0.95f)
        engine.setPitch(1.0f)

        // Primary path: synthesize TTS to a temporary WAV, normalize & boost speech loudness,
        // and play via MediaPlayer on USAGE_ALARM with LoudnessEnhancer (+14 dB) so speech is
        // guaranteed loud on Samsung/Xiaomi/Android devices that throttle direct TTS output.
        val wavFile = synthesizeTtsToWav(engine, sanitized)
        if (wavFile != null && wavFile.exists() && wavFile.length() > 44L) {
            try {
                amplifyWavPcmInPlace(wavFile, boostMultiplier = 2.6)
                val played = playUriWithMediaPlayer(
                    uri = Uri.fromFile(wavFile),
                    maxDurationMs = 10_000L,
                    enhancerGainMb = 1400
                )
                if (played) return
            } finally {
                runCatching { wavFile.delete() }
            }
        }

        // Fallback path: direct TTS playback if synthesizeToFile is unsupported by the engine
        val utteranceId = UUID.randomUUID().toString()
        withTimeoutOrNull(8_000L) {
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

                scope.launch(Dispatchers.Main) {
                    val result = runCatching {
                        engine.speak(sanitized, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                    }.getOrDefault(TextToSpeech.ERROR)
                    if (result != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(Unit)
                    }
                }

                cont.invokeOnCancellation {
                    runCatching { engine.stop() }
                }
            }
        }
    }

    private suspend fun synthesizeTtsToWav(engine: TextToSpeech, text: String): File? {
        val outFile = File(context.cacheDir, "tts_${UUID.randomUUID()}.wav")
        val utteranceId = UUID.randomUUID().toString()
        val success = withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine { cont ->
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId && cont.isActive) cont.resume(true)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && cont.isActive) cont.resume(false)
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) cont.resume(false)
                    }
                })

                val params = Bundle()
                scope.launch(Dispatchers.Main) {
                    val result = runCatching {
                        engine.synthesizeToFile(text, params, outFile, utteranceId)
                    }.getOrDefault(TextToSpeech.ERROR)
                    if (result != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(false)
                    }
                }

                cont.invokeOnCancellation {
                    runCatching { engine.stop() }
                    runCatching { outFile.delete() }
                }
            }
        } == true

        return if (success && outFile.exists() && outFile.length() > 44L) {
            outFile
        } else {
            runCatching { outFile.delete() }
            null
        }
    }

    /**
     * Peak-normalizes and applies gentle tanh soft-limiting gain to a 16-bit PCM WAV file
     * produced by Android TTS so spoken announcements are loud and crisp without harsh clipping.
     */
    private fun amplifyWavPcmInPlace(wavFile: File, boostMultiplier: Double) {
        runCatching {
            RandomAccessFile(wavFile, "rw").use { raf ->
                val fileLen = raf.length()
                if (fileLen <= 44L) return

                val header = ByteArray(minOf(fileLen.toInt(), 256))
                raf.seek(0)
                raf.readFully(header)

                // Locate "data" chunk offset safely (some TTS engines insert extra metadata chunks)
                var dataOffset = -1
                for (i in 12 until header.size - 8) {
                    if (header[i] == 'd'.code.toByte() &&
                        header[i + 1] == 'a'.code.toByte() &&
                        header[i + 2] == 't'.code.toByte() &&
                        header[i + 3] == 'a'.code.toByte()
                    ) {
                        dataOffset = i + 8
                        break
                    }
                }
                if (dataOffset < 0 || dataOffset >= fileLen) return

                val pcmLen = (fileLen - dataOffset).toInt()
                if (pcmLen <= 2) return
                val pcmBytes = ByteArray(pcmLen)
                raf.seek(dataOffset.toLong())
                raf.readFully(pcmBytes)

                val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val sampleCount = shortBuf.remaining()
                var maxAbs = 1
                for (i in 0 until sampleCount) {
                    val v = abs(shortBuf.get(i).toInt())
                    if (v > maxAbs) maxAbs = v
                }

                // Normalize up to full scale first, then apply controlled soft-clipping gain
                val normScale = (Short.MAX_VALUE.toDouble() / maxAbs.toDouble()).coerceAtMost(6.0)
                val totalDrive = normScale * boostMultiplier
                for (i in 0 until sampleCount) {
                    val normalized = (shortBuf.get(i).toDouble() / Short.MAX_VALUE.toDouble()) * totalDrive
                    val shaped = tanh(normalized) * 0.98
                    val outVal = (shaped * Short.MAX_VALUE).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    shortBuf.put(i, outVal)
                }

                raf.seek(dataOffset.toLong())
                raf.write(pcmBytes)
            }
        }
    }

    private fun selectBestTtsLocale(engine: TextToSpeech, desired: Locale) {
        if (engine.isLanguageAvailable(desired) >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = desired
            return
        }

        // Search installed languages matching the desired language code (e.g. ar-EG, ar-SA, ar-XA, en-GB)
        val installedMatch = runCatching {
            engine.availableLanguages?.firstOrNull {
                it.language.equals(desired.language, ignoreCase = true) &&
                    engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE
            }
        }.getOrNull()

        if (installedMatch != null) {
            engine.language = installedMatch
            return
        }

        val fallbacks = if (desired.language.equals("ar", ignoreCase = true)) {
            listOf("ar-SA", "ar-EG", "ar-AE", "ar-XA", "ar")
        } else {
            listOf("en-US", "en-GB", "en")
        }

        for (tag in fallbacks) {
            val candidate = Locale.forLanguageTag(tag)
            if (engine.isLanguageAvailable(candidate) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = candidate
                return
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

        val timings = longArrayOf(0L, 450L, 120L, 450L, 120L, 550L)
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

    /**
     * Generates loud, harmonic-rich soft-clipped waveforms that project loudly on phone speakers
     * (significantly higher RMS loudness than plain sine waves).
     */
    private fun generateLoudToneSamples(sampleRate: Int, segments: List<ToneSegment>): ShortArray {
        val totalSamples = segments.sumOf { (sampleRate * it.durationMs) / 1000 }
        val buffer = ShortArray(totalSamples)
        var offset = 0
        for (seg in segments) {
            val count = (sampleRate * seg.durationMs) / 1000
            val fadeLen = minOf(count / 12, 120)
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
                    val raw = sin(2.0 * PI * seg.freqHz * t) +
                        0.55 * sin(2.0 * PI * seg.freqHz * 2.0 * t) +
                        0.35 * sin(2.0 * PI * seg.freqHz * 3.0 * t)
                    tanh(raw * 1.9) * seg.gain * env
                }
                buffer[offset + i] = (sample * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            offset += count
        }
        return buffer
    }

    private fun generateIndustrialSirenSamples(sampleRate: Int): ShortArray {
        val sweepMs = 620
        val gapMs = 140
        val sweepSamples = (sampleRate * sweepMs) / 1000
        val gapSamples = (sampleRate * gapMs) / 1000
        val total = sweepSamples * 2 + gapSamples
        val out = ShortArray(total)
        val fadeLen = 180

        fun writeSweep(startOffset: Int) {
            var phase = 0.0
            for (i in 0 until sweepSamples) {
                val progress = i.toDouble() / sweepSamples
                val freq = 720.0 + (920.0 * progress)
                phase += (2.0 * PI * freq) / sampleRate
                val env = when {
                    i < fadeLen -> i.toDouble() / fadeLen
                    i > sweepSamples - fadeLen -> (sweepSamples - i).toDouble() / fadeLen
                    else -> 1.0
                }
                val rich = sin(phase) + 0.55 * sin(phase * 2.0) + 0.35 * sin(phase * 3.0)
                val driven = tanh(rich * 2.1) * env
                out[startOffset + i] = (driven * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        writeSweep(0)
        writeSweep(sweepSamples + gapSamples)
        return out
    }

    private fun generateHornPulseSamples(sampleRate: Int): ShortArray {
        val pulseMs = 520
        val gapMs = 150
        val pulseSamples = (sampleRate * pulseMs) / 1000
        val gapSamples = (sampleRate * gapMs) / 1000
        val total = pulseSamples * 2 + gapSamples
        val out = ShortArray(total)
        val fadeLen = 150

        fun writePulse(startOffset: Int) {
            for (i in 0 until pulseSamples) {
                val t = i.toDouble() / sampleRate
                val env = when {
                    i < fadeLen -> i.toDouble() / fadeLen
                    i > pulseSamples - fadeLen -> (pulseSamples - i).toDouble() / fadeLen
                    else -> 1.0
                }
                val raw = (
                    0.90 * sin(2.0 * PI * 523.25 * t) +
                        0.70 * sin(2.0 * PI * 659.25 * t) +
                        0.50 * sin(2.0 * PI * 1046.5 * t) +
                        0.30 * sin(2.0 * PI * 1569.75 * t)
                    )
                val driven = tanh(raw * 1.8) * env
                out[startOffset + i] = (driven * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }

        writePulse(0)
        writePulse(pulseSamples + gapSamples)
        return out
    }
}

package io.github.z1d0v.kawahari.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import java.util.UUID

enum class AudioOutputMode(val label: String) {
    AUTO("Auto"),
    BLUETOOTH_INTERCOM("Helmet BT"),
    PHONE_SPEAKER("Speaker"),
    MUTED("Muted"),
}

data class AudioRouteStatus(
    val mode: AudioOutputMode = AudioOutputMode.AUTO,
    val connectedBtName: String? = null,
    val activeLabel: String = "Speaker",
) {
    val isMuted: Boolean get() = mode == AudioOutputMode.MUTED
    val isBluetoothActive: Boolean get() = !isMuted && mode != AudioOutputMode.PHONE_SPEAKER && connectedBtName != null
}

/**
 * Helmet-intercom-friendly voice guidance engine with live audio-device awareness:
 * - Detects connected Cardo/Sena/Bluetooth intercom devices via AudioManager.
 * - Allows instant 1-tap switching between Auto, Helmet BT, Phone Speaker, and Muted.
 * - Uses USAGE_ASSISTANCE_NAVIGATION_GUIDANCE with AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
 *   and a configurable 300 ms silent lead-in so BT channels never clip the first word.
 */
class VoiceGuidanceEngine(
    context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val navAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val speakerAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(navAttributes)
        .build()

    @Volatile
    private var ready = false

    @Volatile
    var outputMode: AudioOutputMode = AudioOutputMode.AUTO
        private set

    var muted: Boolean
        get() = outputMode == AudioOutputMode.MUTED
        set(value) {
            setAudioOutputMode(if (value) AudioOutputMode.MUTED else lastUnmutedMode)
        }

    private var lastUnmutedMode: AudioOutputMode = AudioOutputMode.AUTO

    @Volatile
    var intercomLeadInMs: Long = 300L

    @Volatile
    private var lastPhrase: String? = null

    @Volatile
    private var preferredLocale: Locale = Locale.getDefault()

    private val _routeStatus = MutableStateFlow(AudioRouteStatus())
    val routeStatus: StateFlow<AudioRouteStatus> = _routeStatus

    private var tts: TextToSpeech? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshAudioStatus()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshAudioStatus()
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refreshAudioStatus()

        val appCtx = context.applicationContext
        // Defer TextToSpeech Binder IPC until after the first UI frame draws so cold start stays instant
        Handler(Looper.getMainLooper()).post {
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.apply {
                        applyTtsLocale(this, preferredLocale)
                        setAudioAttributes(navAttributes)
                        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit
                            override fun onDone(utteranceId: String?) {
                                audioManager.abandonAudioFocusRequest(focusRequest)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                audioManager.abandonAudioFocusRequest(focusRequest)
                            }
                        })
                    }
                    ready = true
                }
            }
        }
    }

    fun setLanguage(locale: Locale) {
        preferredLocale = locale
        tts?.let { if (ready) applyTtsLocale(it, locale) }
    }

    private fun applyTtsLocale(engine: TextToSpeech, locale: Locale) {
        val exact = engine.setLanguage(locale)
        if (exact != TextToSpeech.LANG_MISSING_DATA && exact != TextToSpeech.LANG_NOT_SUPPORTED) return
        val base = Locale(locale.language)
        val fallback = engine.setLanguage(base)
        if (fallback != TextToSpeech.LANG_MISSING_DATA && fallback != TextToSpeech.LANG_NOT_SUPPORTED) return
        engine.setLanguage(Locale.US)
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        if (mode != AudioOutputMode.MUTED) {
            lastUnmutedMode = mode
        }
        outputMode = mode
        applyRoutingPreferences()
        refreshAudioStatus()
    }

    fun refreshAudioStatus() {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        val btDevice = outputs.firstOrNull { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        val btName = btDevice?.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (btDevice != null) "Helmet BT" else null

        val activeLabel = when (outputMode) {
            AudioOutputMode.MUTED -> "Muted"
            AudioOutputMode.PHONE_SPEAKER -> "Phone Speaker"
            AudioOutputMode.BLUETOOTH_INTERCOM -> btName ?: "No BT Intercom"
            AudioOutputMode.AUTO -> btName ?: "Phone Speaker"
        }
        _routeStatus.value = AudioRouteStatus(
            mode = outputMode,
            connectedBtName = btName,
            activeLabel = activeLabel,
        )
    }

    private fun applyRoutingPreferences() {
        val engine = tts ?: return
        val useSpeaker = outputMode == AudioOutputMode.PHONE_SPEAKER
        engine.setAudioAttributes(if (useSpeaker) speakerAttributes else navAttributes)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (useSpeaker) {
                    val spk = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (spk != null) audioManager.setCommunicationDevice(spk)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            }
        }
    }

    fun speak(phrase: String) {
        lastPhrase = phrase
        if (outputMode == AudioOutputMode.MUTED || !ready || phrase.isBlank()) return
        val engine = tts ?: return

        applyRoutingPreferences()
        audioManager.requestAudioFocus(focusRequest)
        val lead = if (outputMode == AudioOutputMode.PHONE_SPEAKER) 0L else intercomLeadInMs.coerceIn(0L, 800L)
        if (lead > 0L) {
            engine.playSilentUtterance(lead, TextToSpeech.QUEUE_FLUSH, "lead-${UUID.randomUUID()}")
            engine.speak(phrase, TextToSpeech.QUEUE_ADD, null, "cue-${UUID.randomUUID()}")
        } else {
            engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "cue-${UUID.randomUUID()}")
        }
    }

    fun repeatLast() {
        lastPhrase?.let { speak(it) }
    }

    fun shutdown() {
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
        tts?.shutdown()
        tts = null
        ready = false
    }
}

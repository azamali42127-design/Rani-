package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.RaniLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "RaniVoiceEngine"

/**
 * Lightweight Text-to-Speech helper for reading 6 AI Agents scripts,
 * offline WhatsApp summaries, and notifications aloud when needed.
 * All continuous voice interaction uses RaniLiveStreamManager (no push-to-talk).
 */
class RaniVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLanguage: RaniLanguage = RaniLanguage.ENGLISH
    private var currentSpeechRate: Float = 1.02f
    private var currentPitch: Float = 1.04f
    private var pendingSpeech: Triple<String, RaniLanguage, (() -> Unit)?>? = null
    private var onTtsDoneCallback: (() -> Unit)? = null
    private var ttsFocusRequest: AudioFocusRequest? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                applyTtsLocale(currentLanguage)
                tts?.setSpeechRate(currentSpeechRate)
                tts?.setPitch(currentPitch)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        abandonTtsAudioFocus()
                        val cb = onTtsDoneCallback
                        onTtsDoneCallback = null
                        if (cb != null) {
                            mainHandler.post { cb() }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        abandonTtsAudioFocus()
                        val cb = onTtsDoneCallback
                        onTtsDoneCallback = null
                        if (cb != null) {
                            mainHandler.post { cb() }
                        }
                    }
                })
                ttsReady = true
                pendingSpeech?.let { (text, lang, cb) ->
                    pendingSpeech = null
                    speak(text, lang, cb)
                }
            } else {
                Log.e(TAG, "TextToSpeech init failed with status=$status")
            }
        }
    }

    private fun applyTtsLocale(language: RaniLanguage) {
        val primary = Locale.forLanguageTag(language.bcp47Tag)
        val result = tts?.setLanguage(primary)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.forLanguageTag(language.localeLanguage))
        }
    }

    fun setLanguage(language: RaniLanguage) {
        currentLanguage = language
        if (ttsReady) {
            applyTtsLocale(language)
        }
    }

    fun setVoiceTuning(rate: Float, pitch: Float) {
        currentSpeechRate = rate.coerceIn(0.6f, 1.8f)
        currentPitch = pitch.coerceIn(0.7f, 1.5f)
        if (ttsReady) {
            tts?.setSpeechRate(currentSpeechRate)
            tts?.setPitch(currentPitch)
        }
    }

    fun speak(
        text: String,
        language: RaniLanguage = currentLanguage,
        onComplete: (() -> Unit)? = null
    ) {
        if (text.isBlank()) {
            onComplete?.invoke()
            return
        }
        currentLanguage = language
        if (!ttsReady) {
            pendingSpeech = Triple(text, language, onComplete)
            return
        }
        mainHandler.post {
            applyTtsLocale(language)
            requestTtsAudioFocus()
            onTtsDoneCallback = onComplete
            val utteranceId = UUID.randomUUID().toString()
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    fun stopSpeaking() {
        mainHandler.removeCallbacksAndMessages(null)
        pendingSpeech = null
        onTtsDoneCallback = null
        tts?.stop()
        abandonTtsAudioFocus()
        _isSpeaking.value = false
    }

    private fun requestTtsAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                ttsFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (e: Exception) {
            Log.w(TAG, "TTS audio focus request failed", e)
        }
    }

    private fun abandonTtsAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ttsFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                ttsFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            if (am.mode != AudioManager.MODE_IN_COMMUNICATION) {
                am.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        pendingSpeech = null
        onTtsDoneCallback = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        abandonTtsAudioFocus()
        _isSpeaking.value = false
    }
}

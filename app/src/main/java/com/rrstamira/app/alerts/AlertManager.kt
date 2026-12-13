package com.rrstamira.app.alerts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import com.rrstamira.app.model.AlertSeverity
import java.util.Locale

class AlertManager(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var toneGenerator: ToneGenerator? = null
    private val lastAlertTime = mutableMapOf<String, Long>()

    var enabled: Boolean = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            isTtsReady = false
        }
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, 90)
        }.getOrNull()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val ruLocale = Locale("ru", "RU")
            val res = tts?.setLanguage(ruLocale)
            isTtsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(1.02f)
        }
    }

    fun triggerIfAllowed(
        key: String,
        spokenText: String,
        severity: AlertSeverity,
        cooldownMs: Long = 45_000L
    ): Boolean {
        val now = System.currentTimeMillis()
        val prev = lastAlertTime[key] ?: 0L
        if (now - prev < cooldownMs) return false
        lastAlertTime[key] = now

        if (enabled) {
            playBeep(severity)
            speak(spokenText)
        }
        return true
    }

    fun speakTest() {
        playBeep(AlertSeverity.WARNING)
        speak("Проверка оповещений Эр Эр Стамира. Голосовой контроль активен.")
    }

    private fun playBeep(severity: AlertSeverity) {
        runCatching {
            val tone = if (severity == AlertSeverity.CRITICAL) {
                ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
            } else {
                ToneGenerator.TONE_PROP_BEEP2
            }
            val duration = if (severity == AlertSeverity.CRITICAL) 650 else 300
            toneGenerator?.startTone(tone, duration)
        }
    }

    private fun speak(text: String) {
        if (!isTtsReady) return
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "rr_stamira_${System.nanoTime()}")
        }
    }

    fun resetCooldowns() {
        lastAlertTime.clear()
    }

    fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        runCatching { toneGenerator?.release() }
    }
}

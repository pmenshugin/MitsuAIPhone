package ru.mitsu.aiphone

import android.app.*
import android.content.Intent
import android.os.*
import android.speech.*
import android.net.Uri
import android.media.AudioManager
import android.media.ToneGenerator
import java.util.Locale
import org.json.JSONArray

class MitsuListeningService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private lateinit var tones: ToneGenerator
    private var waitingForCommand = false
    private var wakeTonePlayed = false
    private var restarting = false
    private val handler = Handler(Looper.getMainLooper())
    private val channel = "mitsu_listener"
    private val statusPrefs by lazy { getSharedPreferences("mitsu_diagnostics", MODE_PRIVATE) }

    private fun reportStatus(message: String) {
        statusPrefs.edit().putString("status", message).apply()
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, message))
    }

    private fun errorDescription(error: Int): String {
        val label = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "ошибка аудиозаписи"
            SpeechRecognizer.ERROR_CLIENT -> "ошибка клиента распознавания"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "нет разрешения на микрофон"
            SpeechRecognizer.ERROR_NETWORK -> "ошибка сети"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "тайм-аут сети"
            SpeechRecognizer.ERROR_NO_MATCH -> "речь не распознана"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "сервис распознавания занят"
            SpeechRecognizer.ERROR_SERVER -> "ошибка сервера распознавания"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "не услышана речь"
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "слишком много запросов"
            else -> "неизвестная ошибка"
        }
        return "$label (код $error)"
    }

    override fun onCreate() {
        super.onCreate()
        tones = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
        createChannel()
        val notification = Notification.Builder(this, channel)
            .setContentTitle("Мицу активна")
            .setContentText("Ожидание обращения «Мицу»")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true).build()
        startForeground(12, notification)
        reportStatus("Служба запущена. Подключаю распознавание")
        beginListening()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val c = NotificationChannel(channel, "Мицу — голосовое ожидание", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(c)
        }
    }

    private fun beginListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { reportStatus("На телефоне не найден сервис распознавания речи.") ; return }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { reportStatus("Ошибка распознавания: ${errorDescription(error)}. Перезапускаю…"); scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200 else 700) }
                override fun onResults(results: Bundle?) {
                    val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val phrase = texts?.firstOrNull().orEmpty()
                    handlePhrase(phrase)
                    wakeTonePlayed = false
                    scheduleRestart(400)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val recognized = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val phrase = recognized?.firstOrNull() ?: ""
                    if (phrase.isNotBlank()) reportStatus("Слышу: $phrase")
                    if (!waitingForCommand && containsWakeWord(phrase) && !wakeTonePlayed) {
                        wakeTonePlayed = true
                        tones.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                // Do not force offline mode: many Huawei devices lack the offline Russian model.
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            recognizer?.startListening(intent)
        } catch (e: Exception) { reportStatus("Не удалось запустить распознавание: ${e.localizedMessage ?: e.javaClass.simpleName}"); scheduleRestart(1500) }
    }

    private fun normalize(raw: String): String =
        raw.lowercase(Locale("ru")).replace("ё", "е")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private fun containsWakeWord(raw: String): Boolean {
        val phrase = normalize(raw)
        return phrase.contains("мицу") || phrase.contains("митсу") ||
            phrase.contains("ми цу") || phrase.contains("митцу")
    }

    private fun handlePhrase(raw: String) {
        val phrase = normalize(raw)
        if (!waitingForCommand) {
            val wake = listOf("мицу", "митсу", "ми цу", "митцу")
                .map { it to phrase.indexOf(it) }
                .filter { it.second >= 0 }
                .minByOrNull { it.second }
            if (wake != null) {
                waitingForCommand = true
                if (!wakeTonePlayed) tones.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                val afterWake = phrase.substring(wake.second + wake.first.length).trim()
                if (afterWake.isNotBlank()) processCommand(afterWake)
                else handler.postDelayed({
                    if (waitingForCommand) {
                        waitingForCommand = false
                        speak("Не услышала команду. Повторите Мицу.")
                    }
                }, 7000)
            }
            return
        }
        processCommand(phrase)
    }

    private fun processCommand(command: String) {
        waitingForCommand = false
        handler.removeCallbacksAndMessages(null)
        val normalized = normalize(command).replace("пожалуйста", "").trim()
        if (normalized.isBlank()) { waitingForCommand = true; speak("Я слушаю"); return }
        when {
            normalized.contains("позвони") || normalized.contains("набери") -> {
                val query = normalized.substringAfter("позвони", normalized.substringAfter("набери", "")).trim()
                val contact = findContact(query)
                if (contact != null) {
                    speak("Звоню ${contact.first}")
                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(contact.second)}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(dial)
                } else speak("Не нашла такой контакт. Проверьте записную книжку.")
            }
            normalized.contains("время") -> {
                val now = java.text.SimpleDateFormat("HH:mm", Locale("ru")).format(java.util.Date())
                speak("Сейчас $now")
            }
            else -> speak("Команду пока не распознала.")
        }
    }

    private fun findContact(query: String): Pair<String, String>? {
        val arr = try { JSONArray(getSharedPreferences("contacts", MODE_PRIVATE).getString("items", "[]")) }
            catch (_: Exception) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            if (query.isBlank() || name.lowercase(Locale("ru")).contains(query.lowercase(Locale("ru"))))
                return name to o.optString("phone")
        }
        return null
    }

    private fun speak(text: String) {
        val tts = android.speech.tts.TextToSpeech(this, { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                ttsRef?.language = Locale("ru", "RU")
                ttsRef?.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "mitsu_reply")
            }
        }, null)
        ttsRef = tts
    }
    private var ttsRef: android.speech.tts.TextToSpeech? = null

    private fun scheduleRestart(delay: Long = 700) {
        if (restarting) return
        restarting = true
        handler.postDelayed({ restarting = false; beginListening() }, delay)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        ttsRef?.shutdown()
        tones.release()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null

    companion object {
        const val ACTION_STATUS = "ru.mitsu.aiphone.STATUS"
        const val EXTRA_STATUS = "status"
    }
}

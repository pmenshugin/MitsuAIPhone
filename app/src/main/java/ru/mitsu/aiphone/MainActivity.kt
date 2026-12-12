package ru.mitsu.aiphone

import android.Manifest
import android.app.Activity
import android.content.Intent\nimport android.content.BroadcastReceiver\nimport android.content.Context\nimport android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.*
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("contacts", MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private var statusReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 15, 35)
        window.navigationBarColor = Color.rgb(20, 15, 35)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(Color.rgb(20, 15, 35))
        }
        val title = TextView(this).apply {
            text = "MITSU AI PHONE"; textSize = 26f; setTextColor(Color.WHITE)
        }
        status = TextView(this).apply {
            text = "Мицу готова к запуску"; textSize = 16f
            setTextColor(Color.LTGRAY); setPadding(0, 18, 0, 18)
        }
        val start = Button(this).apply {
            text = "Включить ожидание «Мицу»"
            setOnClickListener { requestAndStart() }
        }
        val stop = Button(this).apply {
            text = "Остановить прослушивание"
            setOnClickListener {
                stopService(Intent(this@MainActivity, MitsuListeningService::class.java))
                status.text = "Прослушивание остановлено"
            }
        }
        val add = Button(this).apply {
            text = "Добавить контакт"; setOnClickListener { addContactDialog() }
        }
        val hint = TextView(this).apply {
            text = "Команда: «Мицу» → сигнал → «Позвони Ивану».\\nЗвонок откроется в стандартной звонилке."
            setTextColor(Color.LTGRAY); setPadding(0, 14, 0, 18)
        }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        layout.addView(title); layout.addView(status); layout.addView(start)
        layout.addView(stop); layout.addView(add); layout.addView(hint); layout.addView(list)
        setContentView(ScrollView(this).apply { addView(layout) })
        renderContacts()
    }

    override fun onResume() {
        super.onResume()
        status.text = getSharedPreferences("mitsu_diagnostics", MODE_PRIVATE)
            .getString("status", "Мицу готова к запуску") ?: "Мицу готова к запуску"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                status.text = intent?.getStringExtra(MitsuListeningService.EXTRA_STATUS) ?: status.text
            }
        }
        statusReceiver = receiver
        val filter = IntentFilter(MitsuListeningService.ACTION_STATUS)
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
    }

    override fun onPause() {
        statusReceiver?.let { unregisterReceiver(it) }
        statusReceiver = null
        super.onPause()
    }

    private fun requestAndStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // Notification permission is optional for a foreground service on Android 13+.
            // Do not make microphone startup depend on the user accepting it.
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        startListeningService()
    }

    @Deprecated("Deprecated in Android 6.0; retained for compatibility with the minSdk")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_AUDIO) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListeningService()
        } else {
            status.text = "Для работы Мицу необходимо разрешить доступ к микрофону."
        }
    }

    private fun startListeningService() {
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Не найден системный сервис распознавания речи."
            return
        }
        try {
            val serviceIntent = Intent(this, MitsuListeningService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            status.text = "Служба запущена. Проверяю распознавание…"
        } catch (e: Exception) {
            status.text = "Не удалось запустить Мицу: ${e.localizedMessage ?: "ошибка службы"}"
        }
    }

    private fun addContactDialog() {
        val name = EditText(this).apply { hint = "Имя" }
        val phone = EditText(this).apply { hint = "Номер телефона"; inputType = 3 }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 8)
            addView(name); addView(phone)
        }
        android.app.AlertDialog.Builder(this).setTitle("Новый контакт").setView(box)
            .setPositiveButton("Сохранить") { _, _ ->
                val n = name.text.toString().trim(); val p = phone.text.toString().trim()
                if (n.isNotBlank() && p.isNotBlank()) {
                    val arr = loadContacts()
                    arr.put(JSONObject().put("name", n).put("phone", p))
                    prefs.edit().putString("items", arr.toString()).apply()
                    renderContacts()
                }
            }.setNegativeButton("Отмена", null).show()
    }

    private fun loadContacts(): JSONArray =
        try { JSONArray(prefs.getString("items", "[]")) } catch (_: Exception) { JSONArray() }

    private fun renderContacts() {
        list.removeAllViews()
        val arr = loadContacts()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.addView(TextView(this).apply {
                text = "• ${obj.optString("name")} — ${obj.optString("phone")}"
                textSize = 17f; setTextColor(Color.WHITE); setPadding(0, 8, 0, 8)
            })
        }
    }

    companion object {
        private const val REQUEST_AUDIO = 77
    }
}

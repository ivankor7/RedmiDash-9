package com.redmidash.app

import android.app.AlertDialog
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.os.*
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonParser
import okhttp3.*

class MainActivity : AppCompatActivity() {

    private lateinit var themeEngine: ThemeEngine
    private lateinit var adapter: DashboardAdapter
    private lateinit var tvStatus: TextView
    private lateinit var rootLayout: LinearLayout
    private lateinit var rvDashboard: RecyclerView

    private val client = OkHttpClient()
    private var webSocket: WebSocket? = null
    private val handler = Handler(Looper.getMainLooper())

    private val sleepReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = enterSleepMode()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableWakeAndLockscreen()
        setContentView(R.layout.activity_main)

        themeEngine = ThemeEngine(this)
        rootLayout = findViewById(R.id.rootLayout)
        tvStatus = findViewById(R.id.tvStatus)
        rvDashboard = findViewById(R.id.rvDashboard)

        adapter = DashboardAdapter(themeEngine) { json -> webSocket?.send(json) }
        updateGridSpan()
        rvDashboard.adapter = adapter
        applyTheme()

        findViewById<SeekBar>(R.id.sbBrightness).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) {
                    val lp = window.attributes
                    lp.screenBrightness = (p / 100f).coerceAtLeast(0.05f)
                    window.attributes = lp
                }
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnSettings).setOnClickListener { openSettingsDialog() }

        val filter = IntentFilter("com.redmidash.app.ACTION_SLEEP_NOW")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(sleepReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(sleepReceiver, filter)
        }

        connectWebSocket()
        startPomodoroTicker()
    }

    private fun enableWakeAndLockscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        enableImmersiveMode()
    }

    private fun enableImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
    }

    private fun enterSleepMode() {
        runOnUiThread {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val lp = window.attributes
            lp.screenBrightness = 0.01f
            window.attributes = lp
            tvStatus.text = "● ПК выключен — переход в сон"
            if (themeEngine.rootShutdown) {
                try { Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot -p")) } catch (_: Exception) {}
            } else {
                moveTaskToBack(true)
            }
        }
    }

    private fun connectWebSocket() {
        val req = Request.Builder().url("ws://127.0.0.1:8765").build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                runOnUiThread {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    tvStatus.text = "● Подключено по USB (ПК активен)"
                }
                ws.send("""{"cmd":"refresh_rate","ms":${themeEngine.refreshMs}}""")
            }

            override fun onMessage(ws: WebSocket, text: String) {
                val json = JsonParser.parseString(text).asJsonObject
                if (json.get("type")?.asString == "shutdown") {
                    enterSleepMode()
                    return
                }
                runOnUiThread {
                    adapter.telemetry = json
                    adapter.notifyDataSetChanged()
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                runOnUiThread { tvStatus.text = "● Переподключение к ПК..." }
                handler.postDelayed({ connectWebSocket() }, 2000)
            }
        })
    }

    private fun openSettingsDialog() {
        val options = arrayOf(
            "Сменить тему (${themeEngine.current().name})",
            "Свой цвет акцента (HEX)",
            "Цвет иконки виджета",
            "Стиль виджетов (Плитка / Шкала / График)",
            "Вкл/Выкл виджеты",
            "Частота обновления (${themeEngine.refreshMs} мс)",
            "Сбросить счётчик AI-лимитов",
            "Root-выключение при отключении ПК: ${if (themeEngine.rootShutdown) "ВКЛ" else "ВЫКЛ"}"
        )
        AlertDialog.Builder(this)
            .setTitle("Настройки RedmiDash")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { themeEngine.themeIndex = (themeEngine.themeIndex + 1) % 4; themeEngine.customAccent = 0; applyTheme() }
                    1 -> promptHexColor("Акцентный цвет (напр. #00FFAA)") { themeEngine.customAccent = it; applyTheme() }
                    2 -> pickWidget { id -> promptHexColor("Цвет иконки $id (#RRGGBB)") { themeEngine.setIconColor(id, it); adapter.notifyDataSetChanged() } }
                    3 -> pickWidget { id ->
                        val next = (themeEngine.getDisplayMode(id) + 1) % 3
                        themeEngine.setDisplayMode(id, next); adapter.notifyDataSetChanged()
                    }
                    4 -> pickWidget { id ->
                        themeEngine.setEnabled(id, !themeEngine.isEnabled(id)); adapter.refreshWidgets()
                    }
                    5 -> {
                        themeEngine.refreshMs = if (themeEngine.refreshMs == 1000) 500 else 1000
                        webSocket?.send("""{"cmd":"refresh_rate","ms":${themeEngine.refreshMs}}""")
                    }
                    6 -> webSocket?.send("""{"cmd":"ai_reset"}""")
                    7 -> themeEngine.rootShutdown = !themeEngine.rootShutdown
                }
            }.show()
    }

    private fun pickWidget(onPick: (String) -> Unit) {
        val ids = arrayOf("cpu", "gpu", "ram", "ai", "net", "media", "actions", "clock")
        AlertDialog.Builder(this).setTitle("Выбери виджет").setItems(ids) { _, i -> onPick(ids[i]) }.show()
    }

    private fun promptHexColor(title: String, onColor: (Int) -> Unit) {
        val input = EditText(this).apply { hint = "#00F0FF" }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ ->
                try { onColor(Color.parseColor(input.text.toString().trim())) } catch (_: Exception) {}
            }.show()
    }

    private fun applyTheme() {
        val t = themeEngine.current()
        rootLayout.setBackgroundColor(t.bg)
        tvStatus.setTextColor(t.accent)
        adapter.notifyDataSetChanged()
    }

    private fun updateGridSpan() {
        val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        rvDashboard.layoutManager = GridLayoutManager(this, if (isLand) 3 else 2)
    }

    private fun startPomodoroTicker() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                adapter.tickPomodoro()
                handler.postDelayed(this, 1000)
            }
        }, 1000)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGridSpan()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(sleepReceiver)
        webSocket?.close(1000, null)
    }
}

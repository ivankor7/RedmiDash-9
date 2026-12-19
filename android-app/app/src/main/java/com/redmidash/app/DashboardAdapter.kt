package com.redmidash.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonObject
import java.text.SimpleDateFormat
import java.util.*

class DashboardAdapter(
    private val themeEngine: ThemeEngine,
    private val sendCmd: (String) -> Unit
) : RecyclerView.Adapter<DashboardAdapter.VH>() {

    var activeWidgets: List<String> = themeEngine.getOrder().filter { themeEngine.isEnabled(it) }
    var telemetry: JsonObject? = null
    private var pomoSeconds = 25 * 60
    private var pomoRunning = false

    fun tickPomodoro() {
        if (pomoRunning && pomoSeconds > 0) {
            pomoSeconds--
            val idx = activeWidgets.indexOf("clock")
            if (idx >= 0) notifyItemChanged(idx)
        }
    }

    fun refreshWidgets() {
        activeWidgets = themeEngine.getOrder().filter { themeEngine.isEnabled(it) }
        notifyDataSetChanged()
    }

    class VH(val container: LinearLayout) : RecyclerView.ViewHolder(container)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val density = parent.context.resources.displayMetrics.density
        val cardHeight = (128 * density).toInt()
        val margin = (4 * density).toInt()
        val padH = (10 * density).toInt()
        val padV = (8 * density).toInt()

        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, cardHeight
            ).apply { setMargins(margin, margin, margin, margin) }
        }
        return VH(card)
    }

    override fun getItemCount() = activeWidgets.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val id = activeWidgets[position]
        val ctx = holder.container.context
        val theme = themeEngine.current()
        val iconColor = themeEngine.getIconColor(id)
        val data = telemetry

        holder.container.removeAllViews()

        val temp = when (id) {
            "cpu" -> data?.getAsJsonObject("cpu")?.get("temp")?.asFloat ?: 0f
            "gpu" -> data?.getAsJsonObject("gpu")?.get("temp")?.asFloat ?: 0f
            else -> 0f
        }
        val isHot = temp >= 80f

        holder.container.background = GradientDrawable().apply {
            cornerRadius = 28f
            setColor(theme.cardBg)
            setStroke(if (isHot) 4 else 2, if (isHot) Color.parseColor("#FF3B30") else theme.cardBorder)
        }

        val header = TextView(ctx).apply {
            text = when (id) {
                "cpu" -> "⚡ CPU • Ryzen 7500F"
                "gpu" -> "🎮 GPU • RTX 4060"
                "ram" -> "💾 RAM & Диск"
                "ai" -> "✨ AI Лимиты"
                "net" -> "🌐 Сеть"
                "media" -> "🎵 Медиа"
                "actions" -> "🚀 Быстрые кнопки"
                else -> "🕒 Часы & Pomodoro"
            }
            setTextColor(iconColor)
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        holder.container.addView(header)

        when (id) {
            "cpu" -> {
                val cpu = data?.getAsJsonObject("cpu")
                val load = cpu?.get("load")?.asFloat ?: 0f
                val freq = cpu?.get("freq")?.asInt ?: 0
                addMetricBody(holder.container, id, load, "${load.toInt()}%", "$temp°C • $freq MHz", iconColor, isHot, theme)
            }
            "gpu" -> {
                val gpu = data?.getAsJsonObject("gpu")
                val load = gpu?.get("load")?.asFloat ?: 0f
                val vUsed = gpu?.get("vram_used")?.asFloat ?: 0f
                val vTot = gpu?.get("vram_total")?.asFloat ?: 8f
                addMetricBody(holder.container, id, load, "${load.toInt()}%", "$temp°C • $vUsed/$vTot GB", iconColor, isHot, theme)
            }
            "ram" -> {
                val ram = data?.getAsJsonObject("ram")
                val disk = data?.getAsJsonObject("disk")
                val pct = ram?.get("pct")?.asFloat ?: 0f
                val sub = "${ram?.get("used")?.asFloat ?: 0f}/${ram?.get("total")?.asFloat ?: 0f} GB • SSD ${disk?.get("pct")?.asInt ?: 0}% (${disk?.get("temp")?.asFloat ?: 0f}°C)"
                addMetricBody(holder.container, id, pct, "${pct.toInt()}%", sub, iconColor, false, theme)
            }
            "ai" -> {
                val ai = data?.getAsJsonObject("ai")
                val rem = ai?.get("remaining")?.asInt ?: 500
                val lim = ai?.get("limit")?.asInt ?: 500
                val sec = ai?.get("reset_in_sec")?.asInt ?: 0
                val pct = (rem.toFloat() / lim.coerceAtLeast(1)) * 100f
                val hrs = sec / 3600; val mins = (sec % 3600) / 60
                addMetricBody(holder.container, id, pct, "$rem", "Сброс через ${hrs}ч ${mins}м", iconColor, false, theme)
            }
            "net" -> {
                val net = data?.getAsJsonObject("net")
                val tv = TextView(ctx).apply {
                    text = "↓ ${net?.get("dl")?.asFloat ?: 0f} Мбит/с\n↑ ${net?.get("ul")?.asFloat ?: 0f} Мбит/с\nPing: ${net?.get("ping")?.asInt ?: 0} мс"
                    setTextColor(theme.textPrimary); textSize = 15f; setPadding(0, 12, 0, 0)
                }
                holder.container.addView(tv)
            }
            "media" -> {
                val media = data?.getAsJsonObject("media")
                val vol = data?.get("volume")?.asInt ?: 50
                holder.container.addView(TextView(ctx).apply {
                    text = "${media?.get("title")?.asString ?: "—"}\n${media?.get("artist")?.asString ?: ""}"
                    setTextColor(theme.textPrimary); textSize = 12f; maxLines = 2
                })
                val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
                listOf("⏮" to "prev", "⏯" to "toggle", "⏭" to "next").forEach { (sym, act) ->
                    row.addView(Button(ctx).apply {
                        text = sym; minWidth = 0; setPadding(18, 2, 18, 2)
                        setOnClickListener { sendCmd("""{"cmd":"media","action":"$act"}""") }
                    })
                }
                holder.container.addView(row)
                holder.container.addView(SeekBar(ctx).apply {
                    max = 100; progress = vol
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) sendCmd("""{"cmd":"volume","value":$p}""")
                        }
                        override fun onStartTrackingTouch(s: SeekBar?) {}
                        override fun onStopTrackingTouch(s: SeekBar?) {}
                    })
                })
            }
            "actions" -> {
                val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 0) }
                val actions = data?.getAsJsonArray("actions")
                val row1 = LinearLayout(ctx); val row2 = LinearLayout(ctx)
                actions?.forEachIndexed { idx, el ->
                    val obj = el.asJsonObject
                    val btn = Button(ctx).apply {
                        text = obj.get("label").asString
                        textSize = 11f
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 2, 4, 2) }
                        setOnClickListener { sendCmd("""{"cmd":"quick_action","id":"${obj.get("id").asString}"}""") }
                    }
                    if (idx < 2) row1.addView(btn) else row2.addView(btn)
                }
                grid.addView(row1); grid.addView(row2)
                holder.container.addView(grid)
            }
            "clock" -> {
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                val dateStr = SimpleDateFormat("EEE, d MMM", Locale("ru")).format(Date())
                holder.container.addView(TextView(ctx).apply {
                    text = "$timeStr   ($dateStr)"; textSize = 20f; setTextColor(theme.textPrimary)
                })
                val pMin = pomoSeconds / 60; val pSec = pomoSeconds % 60
                val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
                row.addView(TextView(ctx).apply {
                    text = String.format("🍅 %02d:%02d  ", pMin, pSec)
                    textSize = 16f; setTextColor(iconColor)
                })
                row.addView(Button(ctx).apply {
                    text = if (pomoRunning) "Пауза" else "Старт"
                    setOnClickListener { pomoRunning = !pomoRunning; notifyItemChanged(position) }
                })
                row.addView(Button(ctx).apply {
                    text = "↺"
                    setOnClickListener { pomoRunning = false; pomoSeconds = 25 * 60; notifyItemChanged(position) }
                })
                holder.container.addView(row)
            }
        }
    }

    private fun addMetricBody(
        parent: LinearLayout, id: String, pct: Float, mainLabel: String,
        subLabel: String, color: Int, isHot: Boolean, theme: DashTheme
    ) {
        val ctx = parent.context
        val density = ctx.resources.displayMetrics.density
        when (themeEngine.getDisplayMode(id)) {
            1 -> {
                val gauge = CircularGaugeView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (56 * density).toInt())
                    update(pct, mainLabel, color, isHot)
                }
                parent.addView(gauge)
            }
            2 -> {
                val spark = LiveSparklineView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (44 * density).toInt())
                    push(pct, color, isHot)
                }
                parent.addView(TextView(ctx).apply { text = mainLabel; textSize = 18f; setTextColor(theme.textPrimary) })
                parent.addView(spark)
            }
            else -> {
                parent.addView(TextView(ctx).apply {
                    text = mainLabel; textSize = 30f; setTextColor(if (isHot) Color.RED else theme.textPrimary)
                    setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
                })
            }
        }
        parent.addView(TextView(ctx).apply {
            text = subLabel; textSize = 11f; setTextColor(theme.textSecondary); gravity = Gravity.CENTER_HORIZONTAL
        })
    }
}

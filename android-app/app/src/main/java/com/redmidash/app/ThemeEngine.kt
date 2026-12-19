package com.redmidash.app

import android.content.Context
import android.graphics.Color

data class DashTheme(
    val name: String,
    val bg: Int,
    val cardBg: Int,
    val cardBorder: Int,
    val accent: Int,
    val textPrimary: Int,
    val textSecondary: Int
)

class ThemeEngine(context: Context) {
    private val prefs = context.getSharedPreferences("redmidash_prefs", Context.MODE_PRIVATE)

    val presets = listOf(
        DashTheme("Cyber Neon", Color.parseColor("#080B12"), Color.parseColor("#111726"), Color.parseColor("#00F0FF"), Color.parseColor("#00F0FF"), Color.WHITE, Color.parseColor("#8A99B5")),
        DashTheme("Pure Dark", Color.parseColor("#000000"), Color.parseColor("#121212"), Color.parseColor("#2A2A2A"), Color.parseColor("#BB86FC"), Color.WHITE, Color.parseColor("#888888")),
        DashTheme("Minimal Light", Color.parseColor("#F2F4F8"), Color.parseColor("#FFFFFF"), Color.parseColor("#DCE2EC"), Color.parseColor("#2563EB"), Color.parseColor("#111827"), Color.parseColor("#6B7280")),
        DashTheme("Glass", Color.parseColor("#0F172A"), Color.parseColor("#28FFFFFF"), Color.parseColor("#55FFFFFF"), Color.parseColor("#38BDF8"), Color.WHITE, Color.parseColor("#CBD5E1"))
    )

    var themeIndex: Int
        get() = prefs.getInt("theme_idx", 0)
        set(v) = prefs.edit().putInt("theme_idx", v).apply()

    var customAccent: Int
        get() = prefs.getInt("custom_accent", 0)
        set(v) = prefs.edit().putInt("custom_accent", v).apply()

    var customCardBg: Int
        get() = prefs.getInt("custom_card_bg", 0)
        set(v) = prefs.edit().putInt("custom_card_bg", v).apply()

    var refreshMs: Int
        get() = prefs.getInt("refresh_ms", 1000)
        set(v) = prefs.edit().putInt("refresh_ms", v).apply()

    var rootShutdown: Boolean
        get() = prefs.getBoolean("root_shutdown", false)
        set(v) = prefs.edit().putBoolean("root_shutdown", v).apply()

    fun current(): DashTheme {
        val base = presets[themeIndex.coerceIn(0, presets.lastIndex)]
        return base.copy(
            accent = if (customAccent != 0) customAccent else base.accent,
            cardBg = if (customCardBg != 0) customCardBg else base.cardBg
        )
    }

    fun getIconColor(widgetId: String): Int =
        prefs.getInt("icon_color_$widgetId", current().accent)

    fun setIconColor(widgetId: String, color: Int) =
        prefs.edit().putInt("icon_color_$widgetId", color).apply()

    fun getDisplayMode(widgetId: String): Int = prefs.getInt("mode_$widgetId", 1)
    fun setDisplayMode(widgetId: String, mode: Int) = prefs.edit().putInt("mode_$widgetId", mode).apply()

    fun isEnabled(widgetId: String): Boolean = prefs.getBoolean("en_$widgetId", true)
    fun setEnabled(widgetId: String, enabled: Boolean) = prefs.edit().putBoolean("en_$widgetId", enabled).apply()

    fun getOrder(): MutableList<String> {
        val default = "cpu,gpu,ram,ai,net,media,actions,clock"
        return prefs.getString("order", default)!!.split(",").toMutableList()
    }

    fun saveOrder(list: List<String>) =
        prefs.edit().putString("order", list.joinToString(",")).apply()
}

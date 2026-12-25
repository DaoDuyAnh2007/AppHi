package com.hifami.autoharvest

import android.content.Context

object BotConfig {
    private const val PREFS_NAME = "hifami_bot_config"
    private const val KEY_THRESHOLD = "match_threshold"
    private const val KEY_INTERVAL_MS = "scan_interval_ms"
    private const val KEY_COOLDOWN_MS = "tap_cooldown_ms"

    fun getThreshold(context: Context): Float =
        prefs(context).getFloat(KEY_THRESHOLD, 0.82f)

    fun setThreshold(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_THRESHOLD, value.coerceIn(0.60f, 0.98f)).apply()
    }

    fun getScanIntervalMs(context: Context): Long =
        prefs(context).getLong(KEY_INTERVAL_MS, 2000L)

    fun setScanIntervalMs(context: Context, valueMs: Long) {
        prefs(context).edit().putLong(KEY_INTERVAL_MS, valueMs.coerceIn(500L, 10000L)).apply()
    }

    fun getTapCooldownMs(context: Context): Long =
        prefs(context).getLong(KEY_COOLDOWN_MS, 2500L)

    fun setTapCooldownMs(context: Context, valueMs: Long) {
        prefs(context).edit().putLong(KEY_COOLDOWN_MS, valueMs.coerceIn(500L, 10000L)).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

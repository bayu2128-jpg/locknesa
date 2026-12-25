package id.venice.locknesa

import android.content.Context

object Prefs {
    private const val FILE = "locknesa"
    private const val KEY_PASS = "pass"
    private const val KEY_LOCKED = "locked"
    private const val KEY_PAUSE = "pause_until"

    const val DEFAULT_PASS = "123456"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun password(c: Context): String = sp(c).getString(KEY_PASS, DEFAULT_PASS) ?: DEFAULT_PASS
    fun setPassword(c: Context, p: String) = sp(c).edit().putString(KEY_PASS, p).apply()

    fun isLocked(c: Context): Boolean = sp(c).getBoolean(KEY_LOCKED, false)
    fun setLocked(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_LOCKED, v).apply()

    fun pausedUntil(c: Context): Long = sp(c).getLong(KEY_PAUSE, 0L)
    fun pause(c: Context, ms: Long) =
        sp(c).edit().putLong(KEY_PAUSE, System.currentTimeMillis() + ms).apply()
}

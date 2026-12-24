package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import kotlin.math.ceil

data class CookingClock(val total: Int, val paused: Int, val deadline: Long = 0, val finished: Boolean = false) {
    fun remaining(now: Long): Int = if (deadline > 0) ceil((deadline - now).coerceAtLeast(0) / 1000.0).toInt() else paused
}

class CookingTimer(private val context: Context, val key: String, private val title: String) {
    companion object {
        private const val STORE = "cooking_timers_v1"
        fun key(uid: String, recipeId: String, step: Int) = "$uid|$recipeId|$step"
        fun restore(context: Context) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            context.getSharedPreferences(STORE, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (key.startsWith("$uid|") && value is String) runCatching {
                    val data = JSONObject(value)
                    val timer = CookingTimer(context, key, data.optString("title", "Hẹn giờ nấu ăn"))
                    val state = timer.read(0)
                    if (state.deadline > 0) timer.save(state)
                }
            }
        }
        fun cancelUser(context: Context, uid: String) {
            val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            prefs.all.keys.filter { it.startsWith("$uid|") }.forEach { key ->
                CookingTimer(context, key, "").cancel()
                prefs.edit().remove(key).apply()
            }
        }
    }
    private val prefs get() = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    fun read(initial: Int): CookingClock = runCatching {
        val raw = prefs.getString(key, null) ?: return CookingClock(initial, initial)
        val obj = JSONObject(raw)
        CookingClock(obj.getInt("total"), obj.getInt("paused"), obj.optLong("deadline"), obj.optBoolean("finished"))
    }.getOrDefault(CookingClock(initial, initial))
    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun pending(): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, CookingAlarmReceiver::class.java).setAction("com.example.COOKING_ALARM").setData(Uri.parse("bepai-timer:" + Uri.encode(key)))
            .putExtra("key", key).putExtra("title", title), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun cancel() { context.getSystemService(AlarmManager::class.java).cancel(pending()) }
    fun save(clock: CookingClock): CookingClock {
        prefs.edit().putString(key, JSONObject().put("total", clock.total).put("paused", clock.paused).put("deadline", clock.deadline)
            .put("finished", clock.finished).put("title", title).toString()).apply()
        cancel()
        if (clock.deadline > 0) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            try {
                if (exactAllowed()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, clock.deadline, pending())
                else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, clock.deadline, pending())
            } catch (_: SecurityException) { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, clock.deadline, pending()) }
        }
        return clock
    }
    fun toggle(clock: CookingClock, now: Long = System.currentTimeMillis()): CookingClock =
        if (clock.deadline > now) save(clock.copy(paused = clock.remaining(now), deadline = 0))
        else {
            val seconds = clock.remaining(now).takeIf { it > 0 } ?: clock.total
            save(clock.copy(paused = seconds, deadline = now + seconds * 1000L, finished = false))
        }
    fun add(clock: CookingClock, seconds: Int, now: Long = System.currentTimeMillis()): CookingClock {
        val remaining = (clock.remaining(now) + seconds).coerceIn(0, 14400)
        val notStarted = clock.deadline == 0L && clock.paused == clock.total
        return save(clock.copy(total = if (notStarted) remaining else maxOf(clock.total, remaining), paused = remaining,
            deadline = if (clock.deadline > now) now + remaining * 1000L else 0, finished = false))
    }
    /** Stops the timer and restores the step's original duration, whatever was added or removed. */
    fun reset(seconds: Int): CookingClock = save(CookingClock(seconds, seconds))
    fun finish() { save(read(0).copy(paused = 0, deadline = 0, finished = true)) }
}

class CookingAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        configureAppCheck(context, null)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
            CookingTimer.restore(context); return
        }
        val key = intent.getStringExtra("key") ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (!key.startsWith("$uid|")) return
        val title = intent.getStringExtra("title") ?: "Bước nấu ăn"
        val timer = CookingTimer(context, key, title)
        val clock = timer.read(0)
        if (clock.deadline == 0L) return
        if (clock.deadline > System.currentTimeMillis()) { timer.save(clock); return }
        timer.finish()
        AppNotifications.show(context, "timer:$key", "Đã hết giờ", title, timer = true)
    }
}

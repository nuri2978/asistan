package com.nuri.cuzdanim

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray

/** Hatırlatıcıları SharedPreferences'ta tutar, AlarmManager ile zamanlar. */
object Reminders {
    private const val PREFS = "reminders"
    private const val KEY = "json"
    private const val CHANNEL = "hatirlaticilar"
    private const val MAX = 48

    fun save(ctx: Context, json: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json).apply()
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        // Eski alarmları iptal et
        for (i in 0 until MAX) am.cancel(pending(ctx, i, "", "", PendingIntent.FLAG_NO_CREATE) ?: continue)
        val now = System.currentTimeMillis()
        var slot = 0
        for (i in 0 until arr.length()) {
            if (slot >= MAX) break
            val o = arr.optJSONObject(i) ?: continue
            val at = o.optLong("at")
            if (at <= now) continue
            val pi = pending(ctx, slot, o.optString("title"), o.optString("text"), PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            slot++
        }
    }

    private fun pending(ctx: Context, slot: Int, title: String, text: String, flag: Int): PendingIntent? {
        val it = Intent(ctx, ReminderReceiver::class.java).setAction("com.nuri.cuzdanim.REMIND.$slot")
            .putExtra("title", title).putExtra("text", text).putExtra("slot", slot)
        return PendingIntent.getBroadcast(ctx, slot, it, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notify(ctx: Context, slot: Int, title: String, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Hatırlatıcılar", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title.ifBlank { "Hatırlatıcı" })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(1000 + slot, n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.notify(ctx, intent.getIntExtra("slot", 0), intent.getStringExtra("title") ?: "", intent.getStringExtra("text") ?: "")
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Reminders.schedule(ctx)
    }
}

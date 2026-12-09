package id.ac.unimal.bayyina.data.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.ui.main.MainActivity
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Pengingat waktu salat memakai notifikasi lokal terjadwal (AlarmManager).
 * Alarm tidak-eksak dipakai agar tidak membutuhkan izin SCHEDULE_EXACT_ALARM;
 * notifikasi bisa terlambat beberapa menit saat HP dalam mode hemat daya.
 */
object PrayerReminder {
    const val CHANNEL_ID = "prayer_reminder"
    private const val PREFS = "prayer_reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ZONE = "zone"
    private const val KEY_CITY = "city"
    const val EXTRA_KEY = "prayer_key"

    /** Lima waktu salat yang diberi pengingat (tanpa Sunrise). */
    val REMINDER_KEYS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID, context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.notif_channel_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Menyimpan jadwal terbaru lalu menjadwalkan ulang semua pengingat. */
    fun enable(context: Context, day: PrayerDay) {
        val editor = prefs(context).edit().putBoolean(KEY_ENABLED, true).putString(KEY_ZONE, day.timezone).putString(KEY_CITY, day.city)
        day.times.forEach { editor.putString(it.key, it.time) }
        editor.apply()
        scheduleAll(context)
    }

    /** Dipanggil setiap jadwal baru berhasil dimuat, agar jam pengingat tetap akurat. */
    fun refreshIfEnabled(context: Context, day: PrayerDay) {
        if (isEnabled(context) && !day.fromCache) enable(context, day)
    }

    fun disable(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
        val alarm = context.getSystemService(AlarmManager::class.java)
        REMINDER_KEYS.forEach { alarm.cancel(pendingIntent(context, it)) }
    }

    fun scheduleAll(context: Context) {
        if (!isEnabled(context)) return
        REMINDER_KEYS.forEach { schedule(context, it) }
    }

    fun schedule(context: Context, key: String) {
        val p = prefs(context)
        val time = p.getString(key, null) ?: return
        val zone = runCatching { ZoneId.of(p.getString(KEY_ZONE, "Asia/Jakarta")) }.getOrDefault(ZoneId.of("Asia/Jakarta"))
        val local = runCatching { LocalTime.parse(time) }.getOrNull() ?: return
        val now = ZonedDateTime.now(zone)
        var next = now.with(local).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pendingIntent(context, key))
    }

    private fun pendingIntent(context: Context, key: String): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).putExtra(EXTRA_KEY, key)
        return PendingIntent.getBroadcast(
            context, REMINDER_KEYS.indexOf(key), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun labelRes(key: String): Int = PrayerRepository.ORDER.firstOrNull { it.first == key }?.second ?: R.string.prayer_title

    /** Notifikasi contoh untuk memastikan izin dan pengingat berfungsi (dipakai saat demo). */
    fun showTest(context: Context): Boolean {
        if (!canNotify(context)) return false
        post(context, 99, context.getString(R.string.notif_test_title), context.getString(R.string.notif_test_text))
        return true
    }

    fun show(context: Context, key: String) {
        if (!canNotify(context)) return
        val p = prefs(context)
        val name = context.getString(labelRes(key))
        post(
            context, REMINDER_KEYS.indexOf(key) + 1,
            context.getString(R.string.notif_title, name),
            context.getString(R.string.notif_text, p.getString(key, ""), p.getString(KEY_CITY, ""))
        )
    }

    @SuppressLint("MissingPermission") // izin diperiksa di canNotify() sebelum dipanggil
    private fun post(context: Context, id: Int, title: String, text: String) {
        val open = PendingIntent.getActivity(
            context, 100, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Izin dicabut pengguna setelah pengingat diaktifkan: abaikan tanpa force close.
        }
    }
}

/** Menampilkan notifikasi lalu menjadwalkan pengingat yang sama untuk besok. */
class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(PrayerReminder.EXTRA_KEY) ?: return
        if (!PrayerReminder.isEnabled(context)) return
        PrayerReminder.show(context, key)
        PrayerReminder.schedule(context, key)
    }
}

/** Alarm hilang saat HP dinyalakan ulang; jadwalkan kembali. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) PrayerReminder.scheduleAll(context)
    }
}

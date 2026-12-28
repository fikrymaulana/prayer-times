package id.jadwalshalat

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Pengingat untuk waktu di luar shalat wajib. Mati sampai dinyalakan pengguna. */
object ExtraReminders {
    private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun enabled(context: Context): Set<Extra> =
        prefs(context).run { Extra.entries.filter { getBoolean(it.name, false) }.toSet() }

    fun set(context: Context, extra: Extra, on: Boolean) {
        prefs(context).edit().putBoolean(extra.name, on).apply()
        Scheduler.scheduleNext(context)
    }
}

/** Selalu hanya ada satu alarm: pengingat berikutnya. Alarm yang berbunyi memasang yang selanjutnya. */
object Scheduler {
    fun scheduleNext(context: Context, after: Long = System.currentTimeMillis()) {
        val place = Place.load(context) ?: return
        val prayer = PrayerCalculator.nextAfter(after, place.lat, place.lon)
        val extra = PrayerCalculator.nextExtraAfter(after, place.lat, place.lon, ExtraReminders.enabled(context))
        listOfNotNull(prayer?.let { it.prayer.name to it.millis }, extra?.let { it.extra.name to it.millis })
            .minByOrNull { it.second }
            ?.let { (name, millis) -> scheduleAt(context, name, millis) }
        // Terakhir, supaya kegagalan widget tidak pernah membatalkan pengingat.
        PrayerWidget.updateAll(context, after)
        NextPrayerWidget.updateAll(context, after)
    }

    /** name: nama enum [Prayer] atau [Extra]. */
    fun scheduleAt(context: Context, name: String, millis: Long) {
        val intent = Intent(context, PrayerReceiver::class.java)
            .putExtra(PrayerReceiver.EXTRA_PRAYER, name)
            .putExtra(PrayerReceiver.EXTRA_MILLIS, millis)
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }
}

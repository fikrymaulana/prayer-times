package id.jadwalshalat

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Selalu hanya ada satu alarm: waktu shalat berikutnya. Alarm yang berbunyi memasang yang selanjutnya. */
object Scheduler {
    fun scheduleNext(context: Context, after: Long = System.currentTimeMillis()) {
        val place = Place.load(context) ?: return
        PrayerCalculator.nextAfter(after, place.lat, place.lon)?.let { scheduleAt(context, it) }
    }

    fun scheduleAt(context: Context, time: PrayerTime) {
        val intent = Intent(context, PrayerReceiver::class.java)
            .putExtra(PrayerReceiver.EXTRA_PRAYER, time.prayer.name)
            .putExtra(PrayerReceiver.EXTRA_MILLIS, time.millis)
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time.millis, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time.millis, pending)
        }
    }
}

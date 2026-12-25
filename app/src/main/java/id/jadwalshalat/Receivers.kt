package id.jadwalshalat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = Prayer.entries.find { it.name == intent.getStringExtra(EXTRA_PRAYER) } ?: return
        val millis = intent.getLongExtra(EXTRA_MILLIS, 0)
        val now = System.currentTimeMillis()
        Scheduler.scheduleNext(context, maxOf(now, millis))
        // Alarm yang sangat terlambat (misalnya jam ponsel diubah) hanya akan menyesatkan.
        if (now - millis >= MAX_LATE_MILLIS) return
        Notifier.show(context, PrayerTime(prayer, millis))
        if (Notifier.vibrate(context)) {
            // Tahan proses sampai getar selesai; getar berhenti bila prosesnya dimatikan.
            val pending = goAsync()
            Handler(Looper.getMainLooper()).postDelayed(pending::finish, Notifier.VIBRATION_MILLIS + 250)
        }
    }

    companion object {
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_MILLIS = "millis"
        private const val MAX_LATE_MILLIS = 30 * 60_000L
    }
}

/** Alarm hilang saat ponsel dinyalakan ulang, dan salah saat jam atau zona waktu berubah. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Scheduler.scheduleNext(context)
}

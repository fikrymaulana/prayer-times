package id.jadwalshalat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Memasang alarm Ashar beberapa detik lagi lewat jalur yang sama dengan alarm sungguhan. */
class TestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val at = System.currentTimeMillis() + intent.getIntExtra("seconds", 15) * 1000L
        Scheduler.scheduleAt(context, PrayerTime(Prayer.ASR, at))
    }
}

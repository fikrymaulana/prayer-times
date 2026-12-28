package id.jadwalshalat

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import kotlin.math.abs

/**
 * Widget satu baris: shalat saat ini di kiri, shalat berikutnya di kanan. Waktu di luar shalat wajib yang
 * jatuh di antara keduanya ditulis kecil di bawahnya. Seperti [PrayerWidget], jangan memanggil Scheduler di sini.
 */
class NextPrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        updateAll(context, System.currentTimeMillis())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TICK) updateAll(context, System.currentTimeMillis())
        else super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_TICK = "id.jadwalshalat.WIDGET_TICK"
        private const val HOUR = 3_600_000L

        /** after: shalat berikutnya dicari setelah waktu ini. */
        fun updateAll(context: Context, after: Long) {
            // Null di perangkat tanpa dukungan widget.
            val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, NextPrayerWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return

            val views = RemoteViews(context.packageName, R.layout.widget_line)
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                ),
            )
            val place = Place.load(context)
            val next = place?.let { PrayerCalculator.nextAfter(after, it.lat, it.lon) }
            if (place != null && next != null) {
                val current = PrayerCalculator.prayerBefore(next, place.lat, place.lon)
                fill(context, views, current, next, PrayerCalculator.extrasBefore(next, place.lat, place.lon))
            }
            manager.updateAppWidget(widget, views)
        }

        private fun fill(
            context: Context, views: RemoteViews, current: PrayerTime?, next: PrayerTime, extras: List<ExtraTime>,
        ) {
            val now = System.currentTimeMillis()
            views.setViewVisibility(R.id.line_empty, View.GONE)
            views.setViewVisibility(R.id.line_prayers, View.VISIBLE)

            // Jam penuh ditulis sebagai teks; di bawah satu jam, menitnya dijalankan launcher sendiri.
            fun part(prayer: PrayerTime, name: Int, time: Int, hoursText: Int, minutes: Int, plural: Int, format: Int) {
                val hours = (abs(prayer.millis - now) / HOUR).toInt()
                views.setTextViewText(name, prayer.prayer.label)
                views.setTextViewText(time, Notifier.clock(prayer.millis))
                views.setTextViewText(hoursText, context.resources.getQuantityString(plural, hours, hours))
                views.setViewVisibility(hoursText, if (hours > 0) View.VISIBLE else View.GONE)
                views.setViewVisibility(minutes, if (hours > 0) View.GONE else View.VISIBLE)
                views.setChronometerCountDown(minutes, prayer.millis > now)
                views.setChronometer(
                    minutes, SystemClock.elapsedRealtime() + prayer.millis - now, context.getString(format), hours == 0,
                )
            }
            part(
                next, R.id.next_name, R.id.next_time, R.id.next_hours, R.id.next_minutes,
                R.plurals.widget_hours, R.string.widget_countdown,
            )
            views.setViewVisibility(R.id.line_now, if (current == null) View.GONE else View.VISIBLE)
            if (current != null) part(
                current, R.id.now_name, R.id.now_time, R.id.now_hours, R.id.now_minutes,
                R.plurals.widget_hours_since, R.string.widget_since,
            )

            views.setViewVisibility(R.id.line_extras, if (extras.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.line_extras, extras.joinToString("   ") { "${it.extra.label} ${Notifier.clock(it.millis)}" }
            )

            // Teks jam berikutnya yang berubah, di kiri atau kanan.
            val left = (next.millis - now) / HOUR
            listOfNotNull(
                if (left > 0) next.millis - left * HOUR else null,
                current?.let { it.millis + ((now - it.millis) / HOUR + 1) * HOUR },
            ).filter { it < next.millis }.minOrNull()?.let { scheduleTick(context, it + 1000) }
        }

        /** Tanpa membangunkan ponsel: bila layar mati, teks jam diperbarui saat ponsel bangun. */
        private fun scheduleTick(context: Context, millis: Long) {
            val pending = PendingIntent.getBroadcast(
                context, 0, Intent(context, NextPrayerWidget::class.java).setAction(ACTION_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            context.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, millis, 60_000, pending)
        }
    }
}

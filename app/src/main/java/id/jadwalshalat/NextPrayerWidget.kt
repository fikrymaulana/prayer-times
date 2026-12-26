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

/**
 * Widget satu baris: shalat berikutnya, jamnya, dan sisa waktu. Waktu di luar shalat wajib yang jatuh
 * sebelum shalat itu ditulis kecil di bawahnya. Seperti [PrayerWidget], jangan memanggil Scheduler di sini.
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
                val extras = PrayerCalculator.extrasBefore(next, place.lat, place.lon)
                fill(context, views, next, extras)
            }
            manager.updateAppWidget(widget, views)
        }

        private fun fill(context: Context, views: RemoteViews, next: PrayerTime, extras: List<ExtraTime>) {
            val left = next.millis - System.currentTimeMillis()
            val hours = (left / HOUR).toInt()
            views.setViewVisibility(R.id.line_empty, View.GONE)
            views.setViewVisibility(R.id.line_next, View.VISIBLE)
            views.setTextViewText(R.id.line_name, "${next.prayer.label} ${Notifier.clock(next.millis)}")

            // Kurang dari satu jam: hitung mundur menit yang dijalankan launcher sendiri.
            views.setViewVisibility(R.id.line_hours, if (hours > 0) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.line_countdown, if (hours > 0) View.GONE else View.VISIBLE)
            if (hours > 0) {
                views.setTextViewText(
                    R.id.line_hours, context.resources.getQuantityString(R.plurals.widget_hours, hours, hours)
                )
                scheduleTick(context, next.millis - hours * HOUR + 1000)
            }
            views.setChronometer(
                R.id.line_countdown, SystemClock.elapsedRealtime() + left,
                context.getString(R.string.widget_countdown), hours == 0,
            )
            views.setChronometerCountDown(R.id.line_countdown, true)

            views.setViewVisibility(R.id.line_extras, if (extras.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(
                R.id.line_extras, extras.joinToString("   ") { "${it.extra.label} ${Notifier.clock(it.millis)}" }
            )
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

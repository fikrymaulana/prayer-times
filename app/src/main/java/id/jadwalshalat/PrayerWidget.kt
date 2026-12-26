package id.jadwalshalat

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.ZoneId

/**
 * Widget layar utama. Digambar ulang setiap [Scheduler.scheduleNext], jadi berganti tepat di tiap waktu shalat.
 * Di sini jangan memanggil Scheduler: alarm yang sudah jatuh tempo tetapi belum terkirim akan tertimpa.
 */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { draw(context, manager, it, System.currentTimeMillis()) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        draw(context, manager, id, System.currentTimeMillis())

    companion object {
        private const val LIST_MIN_HEIGHT = 120
        private const val ROOMY_MIN_HEIGHT = 160
        private const val LIST_MIN_WIDTH = 230
        private const val COUNTDOWN_MIN_WIDTH = 200

        /** after: shalat berikutnya dicari setelah waktu ini. */
        fun updateAll(context: Context, after: Long) {
            // Null di perangkat tanpa dukungan widget.
            val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, PrayerWidget::class.java))
                .forEach { draw(context, manager, it, after) }
        }

        private fun draw(context: Context, manager: AppWidgetManager, id: Int, after: Long) {
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                ),
            )
            val place = Place.load(context)
            val next = place?.let { PrayerCalculator.nextAfter(after, it.lat, it.lon) }
            if (place != null && next != null) {
                // Ukuran 0 berarti launcher tidak melaporkannya; anggap ukuran bawaan.
                val options = manager.getAppWidgetOptions(id)
                fun size(key: String) = options.getInt(key).let { if (it > 0) it else Int.MAX_VALUE }
                val width = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val height = size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                fill(context, views, place, next, after, roomy = height in ROOMY_MIN_HEIGHT until Int.MAX_VALUE)
                if (width < COUNTDOWN_MIN_WIDTH) views.setViewVisibility(R.id.widget_countdown, View.GONE)
                if (width < LIST_MIN_WIDTH || height < LIST_MIN_HEIGHT) {
                    views.setViewVisibility(R.id.widget_times, View.GONE)
                }
            }
            manager.updateAppWidget(id, views)
        }

        private fun fill(
            context: Context, views: RemoteViews, place: Place, next: PrayerTime, after: Long, roomy: Boolean,
        ) {
            // Selalu diatur: launcher memakai ulang view lama, jadi ukuran sebelumnya bisa tertinggal.
            fun RemoteViews.textSize(id: Int, normal: Float, large: Float) =
                setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, if (roomy) large else normal)
            views.textSize(R.id.widget_name, 15f, 18f)
            views.textSize(R.id.widget_time, 30f, 44f)
            views.textSize(R.id.widget_countdown, 15f, 17f)
            views.setViewVisibility(R.id.widget_empty, View.GONE)
            views.setViewVisibility(R.id.widget_next, View.VISIBLE)
            views.setTextViewText(R.id.widget_name, next.prayer.label)
            views.setTextViewText(R.id.widget_time, Notifier.clock(next.millis))
            // Dihitung oleh launcher sendiri, tanpa membangunkan aplikasi.
            val base = SystemClock.elapsedRealtime() + next.millis - System.currentTimeMillis()
            views.setChronometer(R.id.widget_countdown, base, context.getString(R.string.widget_countdown), true)
            views.setChronometerCountDown(R.id.widget_countdown, true)
            views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)

            val date = Instant.ofEpochMilli(next.millis).atZone(ZoneId.systemDefault()).toLocalDate()
            views.removeAllViews(R.id.widget_times)
            views.setViewVisibility(R.id.widget_times, View.VISIBLE)
            for (time in PrayerCalculator.timesFor(date, place.lat, place.lon)) {
                val color = context.getColor(
                    when {
                        time == next -> R.color.widget_sun
                        time.millis <= after -> R.color.widget_muted
                        else -> R.color.on_panel
                    }
                )
                val cell = RemoteViews(context.packageName, R.layout.widget_time)
                cell.setTextViewText(R.id.cell_name, time.prayer.label)
                cell.setTextViewText(R.id.cell_time, Notifier.clock(time.millis))
                cell.setTextColor(R.id.cell_name, color)
                cell.setTextColor(R.id.cell_time, color)
                cell.textSize(R.id.cell_name, 12f, 13f)
                cell.textSize(R.id.cell_time, 14f, 16f)
                views.addView(R.id.widget_times, cell)
            }
        }
    }
}

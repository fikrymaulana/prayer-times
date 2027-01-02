package id.jadwalshalat

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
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

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        updateAll(context, System.currentTimeMillis())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TICK) updateAll(context, System.currentTimeMillis())
        else super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_TICK = "id.jadwalshalat.WIDGET_TICK"
        private const val HOUR = 3_600_000L

        // Sama dengan jarak di widget_line.xml, dalam dp.
        private const val PADDING_X = 16
        private const val PADDING_Y = 6
        private const val GAP = 12
        private const val MAX_SIZE = 48f

        // Perbandingan terhadap ukuran nama shalat.
        private const val TIME = 0.6f
        private const val LEFT = 0.5f
        private const val EXTRAS = 0.5f
        private const val TIME_GAP = 0.2f
        private const val LINE_GAP = 0.12f
        private const val EXTRAS_GAP = 0.2f
        private const val LINE = 1.18f

        /** after: shalat berikutnya dicari setelah waktu ini. */
        fun updateAll(context: Context, after: Long) {
            // Null di perangkat tanpa dukungan widget.
            val manager: AppWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, NextPrayerWidget::class.java)
            manager.getAppWidgetIds(widget).forEach { draw(context, manager, it, after) }
        }

        private fun draw(context: Context, manager: AppWidgetManager, id: Int, after: Long) {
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
                val extras = PrayerCalculator.extrasBefore(next, place.lat, place.lon)
                    .joinToString("   ") { "${it.extra.label} ${Notifier.clock(it.millis)}" }
                fill(context, views, current, next, extras)
                fitText(context, views, manager.getAppWidgetOptions(id), listOfNotNull(current, next), extras)
            }
            manager.updateAppWidget(id, views)
        }

        private fun fill(
            context: Context, views: RemoteViews, current: PrayerTime?, next: PrayerTime, extras: String,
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
            views.setTextViewText(R.id.line_extras, extras)

            // Teks jam berikutnya yang berubah, di kiri atau kanan.
            val left = (next.millis - now) / HOUR
            listOfNotNull(
                if (left > 0) next.millis - left * HOUR else null,
                current?.let { it.millis + ((now - it.millis) / HOUR + 1) * HOUR },
            ).filter { it < next.millis }.minOrNull()?.let { scheduleTick(context, it + 1000) }
        }

        /** Memperbesar tulisan sampai mengisi widget; nama shalat paling besar, yang lain sebanding dengannya. */
        private fun fitText(
            context: Context, views: RemoteViews, options: Bundle, prayers: List<PrayerTime>, extras: String,
        ) {
            // Ukuran 0 berarti launcher tidak melaporkannya; pakai ukuran terkecil widget.
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 60
            val inner = width - 2 * PADDING_X
            val half = (inner - GAP) / 2f

            // Lebar teks untuk huruf berukuran 1. Angka selebar "tnum" seperti di widget_line.xml; di sebagian
            // huruf, misalnya milik Xiaomi, angka biasa jauh lebih sempit.
            fun unit(text: String, bold: Boolean = false) = Paint().apply {
                textSize = 100f
                typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
                fontFeatureSettings = "tnum"
            }.measureText(text) / 100

            val limits = prayers.map {
                half / (unit(it.prayer.label, bold = true) + TIME_GAP + unit(Notifier.clock(it.millis)) * TIME)
            } + half / (unit("10 hours past") * LEFT) +
                (if (extras.isEmpty()) emptyList() else listOf(inner / (unit(extras) * EXTRAS))) +
                (height - 2 * PADDING_Y) / (LINE * (1 + LEFT) + LINE_GAP +
                    if (extras.isEmpty()) 0f else LINE * EXTRAS + EXTRAS_GAP)
            val size = (limits.min() * 0.96f).coerceIn(12f, MAX_SIZE)

            fun set(ids: List<Int>, ratio: Float) =
                ids.forEach { views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, size * ratio) }
            set(listOf(R.id.now_name, R.id.next_name), 1f)
            set(listOf(R.id.now_time, R.id.next_time), TIME)
            val left = listOf(R.id.now_hours, R.id.now_minutes, R.id.next_hours, R.id.next_minutes)
            set(left, LEFT)
            set(listOf(R.id.line_extras), EXTRAS)

            fun px(ratio: Float) = (size * ratio * context.resources.displayMetrics.density).toInt()
            listOf(R.id.now_time, R.id.next_time).forEach { views.setViewPadding(it, px(TIME_GAP), 0, 0, 0) }
            left.forEach { views.setViewPadding(it, 0, px(LINE_GAP), 0, 0) }
            views.setViewPadding(R.id.line_extras, 0, px(EXTRAS_GAP), 0, 0)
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

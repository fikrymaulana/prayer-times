package id.jadwalshalat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos

/** Lintasan matahari hari ini, tengah malam ke tengah malam, dengan titik pada tiap waktu shalat. */
class SunArcView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var times: List<PrayerTime> = emptyList()
    private var now = 0L

    private val dp = resources.displayMetrics.density
    private val bright = context.getColor(R.color.on_panel)
    private val dim = context.getColor(R.color.on_panel_muted)
    private val panel = context.getColor(R.color.panel)
    private val sun = context.getColor(R.color.sun)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun show(today: List<PrayerTime>, now: Long) {
        times = today
        this.now = now
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val noon = times.find { it.prayer == Prayer.DHUHR } ?: return
        val sunset = times.find { it.prayer == Prayer.MAGHRIB } ?: return
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val margin = 16 * dp

        fun part(millis: Long) = (millis - midnight) / DAY
        fun x(part: Float) = part * width
        fun y(part: Float) = height / 2f - (height / 2f - margin) * cos(2 * PI * (part - part(noon.millis))).toFloat()
        fun trace(from: Float, to: Float) {
            path.rewind()
            path.moveTo(x(from), y(from))
            for (i in 1..STEPS) (from + (to - from) * i / STEPS).let { path.lineTo(x(it), y(it)) }
            canvas.drawPath(path, line)
        }

        val horizon = y(part(sunset.millis))
        line.color = dim
        line.alpha = 90
        line.strokeWidth = 1 * dp
        canvas.drawLine(24 * dp, horizon, width - 24 * dp, horizon, line)

        val current = part(now).coerceIn(0f, 1f)
        line.strokeWidth = 2 * dp
        line.alpha = 110
        trace(current, 1f)
        line.color = bright
        trace(0f, current)

        for (time in times) {
            val p = part(time.millis)
            fill.color = panel
            canvas.drawCircle(x(p), y(p), 7 * dp, fill)
            fill.color = if (time.millis <= now) bright else dim
            canvas.drawCircle(x(p), y(p), 4 * dp, fill)
        }

        // Matahari terisi saat di atas ufuk, berongga saat malam.
        fill.color = panel
        canvas.drawCircle(x(current), y(current), 14 * dp, fill)
        if (y(current) <= horizon) {
            fill.color = sun
            canvas.drawCircle(x(current), y(current), 10 * dp, fill)
        } else {
            line.color = sun
            canvas.drawCircle(x(current), y(current), 9 * dp, line)
        }
    }

    private companion object {
        const val DAY = 86_400_000f
        const val STEPS = 96
    }
}

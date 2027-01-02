package id.jadwalshalat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Piringan mengikuti utara sejati; Ka'bah berada di arah kiblat. Piringan terisi warna saat searah. */
class CompassView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** null: tanpa sensor, piringan digambar dengan utara di atas. */
    var heading: Float? = null
        set(value) { field = value; invalidate() }
    var qibla: Float? = null
        set(value) { field = value; invalidate() }
    var aligned = false
        set(value) { field = value; invalidate() }

    private val dp = resources.displayMetrics.density
    private val ink = context.getColor(R.color.ink)
    private val muted = context.getColor(R.color.muted)
    private val accent = context.getColor(R.color.accent)
    private val onAccent = context.getColor(R.color.on_accent)
    private val surface = context.getColor(R.color.surface)
    private val gold = context.getColor(R.color.sun)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 20 * dp; typeface = context.resources.getFont(R.font.barlow_medium) }
    private val shape = Path()

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f + 10 * dp
        val r = min(width / 2f - 24 * dp, height / 2f - 14 * dp)
        val face = if (aligned) accent else surface
        val marks = if (aligned) onAccent else muted
        val strong = if (aligned) onAccent else ink
        val needle = if (aligned) onAccent else accent

        // Penunjuk tetap: arah bagian atas ponsel.
        fill.color = if (aligned) accent else ink
        shape.rewind()
        shape.moveTo(cx, cy - r - 6 * dp)
        shape.lineTo(cx - 9 * dp, cy - r - 20 * dp)
        shape.lineTo(cx + 9 * dp, cy - r - 20 * dp)
        shape.close()
        canvas.drawPath(shape, fill)

        fill.color = face
        canvas.drawCircle(cx, cy, r, fill)

        val turn = -(heading ?: 0f)
        canvas.save()
        canvas.rotate(turn, cx, cy)
        line.color = marks
        for (deg in 0 until 360 step 5) {
            val major = deg % 30 == 0
            line.strokeWidth = (if (major) 2f else 1f) * dp
            canvas.save()
            canvas.rotate(deg.toFloat(), cx, cy)
            canvas.drawLine(cx, cy - r + 10 * dp, cx, cy - r + (if (major) 20 else 15) * dp, line)
            if (deg % 90 == 0) {
                // Huruf diputar balik supaya selalu tegak dan terbaca.
                val ly = cy - r + 40 * dp
                canvas.rotate(-turn - deg, cx, ly)
                text.color = if (deg == 0) strong else marks
                text.isFakeBoldText = deg == 0
                canvas.drawText(DIRECTIONS[deg / 90], cx, ly - (text.ascent() + text.descent()) / 2, text)
            }
            canvas.restore()
        }

        qibla?.let {
            canvas.rotate(it, cx, cy)
            val top = cy - r + 60 * dp
            val half = 17 * dp
            line.color = needle
            line.strokeWidth = 5 * dp
            canvas.drawLine(cx, cy, cx, top + 2 * half, line)
            fill.color = needle
            canvas.drawCircle(cx, cy, 9 * dp, fill)
            // Ka'bah: kubus dengan pita kiswah emas.
            canvas.drawRoundRect(cx - half, top, cx + half, top + 2 * half, 3 * dp, 3 * dp, fill)
            fill.color = face
            canvas.drawCircle(cx, cy, 4 * dp, fill)
            fill.color = gold
            canvas.drawRect(cx - half, top + 8 * dp, cx + half, top + 12 * dp, fill)
        }
        canvas.restore()
    }

    private companion object { val DIRECTIONS = arrayOf("N", "E", "S", "W") }
}

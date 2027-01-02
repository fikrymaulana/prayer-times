package id.jadwalshalat

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** Layar kalender sebulan. [onCorrected] dipanggil setelah koreksi tanggal diubah. */
class HijriScreen(private val root: View, private val onCorrected: () -> Unit) {
    private val context = root.context
    private val grid = root.findViewById<GridLayout>(R.id.hijri_grid)
    private val events = root.findViewById<ViewGroup>(R.id.hijri_events)
    private var offset = 0

    init {
        val inflater = LayoutInflater.from(context)
        repeat(7 * WEEKS) {
            inflater.inflate(R.layout.hijri_day, grid, false).also { cell ->
                (cell.layoutParams as GridLayout.LayoutParams).columnSpec = GridLayout.spec(it % 7, 1f)
                grid.addView(cell)
            }
        }
        repeat(EVENTS) { inflater.inflate(R.layout.hijri_event, events) }
        root.findViewById<View>(R.id.hijri_previous).setOnClickListener { move(-1) }
        root.findViewById<View>(R.id.hijri_next).setOnClickListener { move(1) }
        root.findViewById<View>(R.id.correction_minus).setOnClickListener { correct(-1) }
        root.findViewById<View>(R.id.correction_plus).setOnClickListener { correct(1) }
        listenForSwipes()
    }

    fun showCurrentMonth() {
        offset = 0
        render()
    }

    // Geser hanya jalan pintas; tombol panah melakukan hal yang sama.
    @SuppressLint("ClickableViewAccessibility")
    private fun listenForSwipes() {
        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(from: MotionEvent?, to: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) < 1.5f * abs(vy)) return false
                move(if (vx < 0) 1 else -1)
                return true
            }
        })
        root.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun move(months: Int) {
        if (HijriCalendar.month(LocalDate.now(), offset + months, HijriCorrection.get(context)) == null) return
        offset += months
        render()
    }

    private fun correct(days: Int) {
        HijriCorrection.set(context, HijriCorrection.get(context) + days)
        render()
        onCorrected()
    }

    fun render() {
        val today = LocalDate.now()
        val correction = HijriCorrection.get(context)
        val month = HijriCalendar.month(today, offset, correction) ?: return
        val last = month.firstDay.plusDays(month.length - 1L)
        val name = HijriCalendar.MONTHS[month.month - 1]
        root.findViewById<TextView>(R.id.hijri_title).text =
            context.getString(R.string.hijri_month, name, month.year)
        root.findViewById<TextView>(R.id.hijri_range).text =
            context.getString(R.string.hijri_range, RANGE.format(month.firstDay), RANGE.format(last))

        val lead = month.firstDay.dayOfWeek.value % 7 // Minggu di kolom pertama
        for (i in 0 until grid.childCount) {
            val day = i - lead + 1
            val cell = grid.getChildAt(i)
            if (day !in 1..month.length) {
                cell.visibility = View.INVISIBLE
                continue
            }
            val date = month.firstDay.plusDays(day - 1L)
            val event = HijriEvent.entries.find { it.month == month.month && it.day == day }
            val isToday = date == today
            cell.visibility = View.VISIBLE
            cell.setBackgroundResource(if (isToday) R.drawable.bg_day_today else 0)
            val eventColor = if (event == null) null else if (isToday) R.color.event_on_panel else R.color.event
            cell.findViewById<TextView>(R.id.day_hijri).apply {
                text = String.format(Locale.ROOT, "%d", day)
                setTextColor(context.getColor(eventColor ?: if (isToday) R.color.on_panel else R.color.ink))
            }
            cell.findViewById<TextView>(R.id.day_gregorian).apply {
                text = String.format(Locale.ROOT, "%d", date.dayOfMonth)
                setTextColor(context.getColor(eventColor ?: if (isToday) R.color.on_panel_muted else R.color.muted))
            }
            cell.contentDescription = listOfNotNull(
                "$day $name", LONG.format(date), event?.label, if (isToday) context.getString(R.string.today) else null,
            ).joinToString(", ")
        }

        HijriCalendar.upcoming(today, EVENTS, correction).forEachIndexed { i, (event, date) ->
            val row = events.getChildAt(i)
            row.findViewById<TextView>(R.id.event_name).text = event.label
            row.findViewById<TextView>(R.id.event_date).text = listOfNotNull(
                "${event.day} ${HijriCalendar.MONTHS[event.month - 1]}", SHORT.format(date),
                if (event.estimated) context.getString(R.string.estimated) else null,
            ).joinToString(", ")
            val days = ChronoUnit.DAYS.between(today, date).toInt()
            row.findViewById<TextView>(R.id.event_in).text = when (days) {
                0 -> context.getString(R.string.today)
                1 -> context.getString(R.string.tomorrow)
                else -> context.getString(R.string.in_days, days)
            }
        }

        root.findViewById<TextView>(R.id.correction_value).setText(
            if (correction < 0) R.string.correction_minus_one
            else if (correction > 0) R.string.correction_plus_one else R.string.correction_zero
        )
        fun enable(id: Int, on: Boolean) = root.findViewById<View>(id).run { isEnabled = on; alpha = if (on) 1f else .35f }
        enable(R.id.correction_minus, correction > HijriCorrection.RANGE.first)
        enable(R.id.correction_plus, correction < HijriCorrection.RANGE.last)
    }

    private companion object {
        const val WEEKS = 6
        const val EVENTS = 3
        val RANGE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
        val LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
    }
}

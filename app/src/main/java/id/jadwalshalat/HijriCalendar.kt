package id.jadwalshalat

import android.content.Context
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

data class HijriDay(val year: Int, val month: Int, val day: Int) {
    val label get() = "$day ${HijriCalendar.MONTHS[month - 1]} $year"
}

/** estimated: harinya baru pasti setelah penetapan pemerintah. */
enum class HijriEvent(val label: String, val month: Int, val day: Int, val estimated: Boolean = false) {
    NEW_YEAR("Islamic New Year", 1, 1),
    ASHURA("Ashura", 1, 10),
    MAWLID("Mawlid", 3, 12),
    ISRA_MIRAJ("Isra Mi'raj", 7, 27),
    MID_SHABAN("Mid-Sha'ban", 8, 15),
    RAMADAN("Start of Ramadan", 9, 1, estimated = true),
    NUZUL("Nuzul al-Qur'an", 9, 17),
    EID_FITR("Eid al-Fitr", 10, 1, estimated = true),
    ARAFAH("Day of Arafah", 12, 9, estimated = true),
    EID_ADHA("Eid al-Adha", 12, 10, estimated = true),
}

/**
 * Kalender Umm al-Qura bawaan Android. Penetapan Kemenag bisa berbeda sehari, jadi semua fungsi menerima
 * correction: +1 berarti tanggal Hijriyah maju satu hari.
 */
object HijriCalendar {
    val MONTHS = listOf(
        "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah",
    )
    /** Rentang tahun yang aman di kalender Umm al-Qura. */
    private val YEARS = 1310..1590

    class Month(val year: Int, val month: Int, val firstDay: LocalDate, val length: Int)

    fun on(date: LocalDate, correction: Int): HijriDay {
        val hijri = HijrahDate.from(date.plusDays(correction.toLong()))
        return HijriDay(
            hijri.get(ChronoField.YEAR), hijri.get(ChronoField.MONTH_OF_YEAR), hijri.get(ChronoField.DAY_OF_MONTH)
        )
    }

    /** Bulan sejauh [offset] dari bulan yang memuat [date]; null di luar rentang kalender. */
    fun month(date: LocalDate, offset: Int, correction: Int): Month? {
        val index = on(date, correction).let { it.year * 12 + it.month - 1 } + offset
        val year = index / 12
        if (year !in YEARS) return null
        val first = HijrahDate.of(year, index % 12 + 1, 1)
        return Month(year, index % 12 + 1, gregorian(first, correction), first.lengthOfMonth())
    }

    fun upcoming(date: LocalDate, count: Int, correction: Int): List<Pair<HijriEvent, LocalDate>> {
        val year = on(date, correction).year
        return (year..year + 1)
            .flatMap { y -> HijriEvent.entries.map { it to gregorian(HijrahDate.of(y, it.month, it.day), correction) } }
            .filter { it.second >= date }.sortedBy { it.second }.take(count)
    }

    private fun gregorian(hijri: HijrahDate, correction: Int) =
        LocalDate.from(hijri).minusDays(correction.toLong())
}

/** Koreksi tanggal pilihan pengguna, -1 sampai +1 hari. */
object HijriCorrection {
    val RANGE = -1..1
    private fun prefs(context: Context) = context.getSharedPreferences("hijri", Context.MODE_PRIVATE)
    fun get(context: Context) = prefs(context).getInt("correction", 0).coerceIn(RANGE)
    fun set(context: Context, days: Int) = prefs(context).edit().putInt("correction", days.coerceIn(RANGE)).apply()
}

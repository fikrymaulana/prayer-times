package id.jadwalshalat

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class HijriCalendarTest {
    private val day = LocalDate.of(2027, 1, 2)

    @Test fun tanggalDanKoreksi() {
        assertEquals("24 Rajab 1448", HijriCalendar.on(day, 0).label)
        assertEquals("25 Rajab 1448", HijriCalendar.on(day, 1).label)
        assertEquals("23 Rajab 1448", HijriCalendar.on(day, -1).label)
    }

    @Test fun bulanIni() {
        val month = HijriCalendar.month(day, 0, 0)!!
        assertEquals(LocalDate.of(2026, 12, 10), month.firstDay)
        assertEquals(30, month.length)
        assertEquals(LocalDate.of(2026, 12, 9), HijriCalendar.month(day, 0, 1)!!.firstDay)
    }

    @Test fun bulanBersambungTanpaCelah() {
        for (correction in HijriCorrection.RANGE) for (offset in -240..240) {
            val month = HijriCalendar.month(day, offset, correction)!!
            val next = HijriCalendar.month(day, offset + 1, correction)!!
            assertEquals(month.firstDay.plusDays(month.length.toLong()), next.firstDay)
            assertEquals(HijriDay(month.year, month.month, 1), HijriCalendar.on(month.firstDay, correction))
        }
        assertNull(HijriCalendar.month(day, 12 * 1000, 0))
    }

    @Test fun hariPentingTerdekat() {
        val events = HijriCalendar.upcoming(day, 3, 0)
        assertEquals(listOf(HijriEvent.ISRA_MIRAJ, HijriEvent.MID_SHABAN, HijriEvent.RAMADAN), events.map { it.first })
        assertEquals(LocalDate.of(2027, 1, 5), events[0].second)
        assertEquals(LocalDate.of(2027, 2, 8), events[2].second)
        // Pergantian tahun Hijriyah.
        assertEquals(HijriEvent.NEW_YEAR, HijriCalendar.upcoming(LocalDate.of(2027, 5, 25), 1, 0).single().first)
    }
}

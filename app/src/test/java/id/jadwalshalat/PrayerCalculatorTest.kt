package id.jadwalshalat

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class PrayerCalculatorTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val lat = -6.56
    private val lon = 106.77
    private val day = LocalDate.of(2026, 12, 25)

    private fun minuteOfDay(t: PrayerTime) =
        Instant.ofEpochMilli(t.millis).atZone(jakarta).run { hour * 60 + minute }

    /** Pembanding: aplikasi Prayer Times di ponsel untuk Kota Bogor, 25 Desember 2026. */
    @Test fun cocokDenganAplikasiAcuan() {
        val expected = listOf(4 * 60 + 15, 11 * 60 + 56, 15 * 60 + 23, 18 * 60 + 11, 19 * 60 + 27)
        val actual = PrayerCalculator.timesFor(day, lat, lon).map(::minuteOfDay)
        println("acuan=$expected hasil=$actual")
        assertEquals(5, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertTrue("$e vs $a", abs(e - a) <= 1) }
    }

    @Test fun waktuTambahan() {
        val times = PrayerCalculator.timesFor(day, lat, lon).associate { it.prayer to it.millis }
        val extras = PrayerCalculator.extrasFor(day, lat, lon).associate { it.extra to it.millis }
        val fajr = times.getValue(Prayer.FAJR)
        assertEquals(10 * 60_000L, fajr - extras.getValue(Extra.IMSAK))

        val maghrib = PrayerCalculator.timesFor(day.minusDays(1), lat, lon).first { it.prayer == Prayer.MAGHRIB }.millis
        assertEquals((fajr - maghrib) / 3.0, (fajr - extras.getValue(Extra.TAHAJUD)).toDouble(), 60_000.0)

        // Matahari naik dari -0,83 ke 4,5 derajat dalam 20 sampai 30 menit di dekat khatulistiwa.
        val dhuha = minuteOfDay(PrayerTime(Prayer.DHUHR, extras.getValue(Extra.DHUHA)))
        println("tambahan=${extras.mapValues { minuteOfDay(PrayerTime(Prayer.DHUHR, it.value)).let { m -> "${m / 60}:${m % 60}" } }}")
        assertTrue("$dhuha", dhuha in 6 * 60..6 * 60 + 10)
    }

    @Test fun pengingatTambahanHanyaYangDipilih() {
        val start = day.atStartOfDay(jakarta).toInstant().toEpochMilli()
        assertNull(PrayerCalculator.nextExtraAfter(start, lat, lon, emptySet(), jakarta))
        var t = start
        val wanted = listOf(Extra.TAHAJUD, Extra.DHUHA)
        repeat(365 * 2) { i ->
            val next = PrayerCalculator.nextExtraAfter(t, lat, lon, wanted.toSet(), jakarta)!!
            assertEquals(wanted[i % 2], next.extra)
            t = next.millis
        }
    }

    @Test fun waktuTambahanDiAntaraShalatWajib() {
        val expected = mapOf(
            Prayer.FAJR to listOf(Extra.TAHAJUD, Extra.IMSAK), Prayer.DHUHR to listOf(Extra.DHUHA),
            Prayer.ASR to emptyList(), Prayer.MAGHRIB to emptyList(), Prayer.ISHA to emptyList(),
        )
        repeat(365) { i ->
            for (time in PrayerCalculator.timesFor(day.plusDays(i.toLong()), lat, lon)) {
                val before = PrayerCalculator.prayerBefore(time, lat, lon, jakarta)!!
                assertEquals(time, PrayerCalculator.nextAfter(before.millis, lat, lon, jakarta))
                val extras = PrayerCalculator.extrasBefore(time, lat, lon, jakarta)
                assertEquals(expected[time.prayer], extras.map { it.extra })
            }
        }
    }

    @Test fun waktuTambahanDiLintangTinggi() {
        val winter = PrayerCalculator.extrasFor(LocalDate.of(2026, 12, 21), 64.0, -21.9).map { it.extra }
        assertEquals(listOf(Extra.TAHAJUD, Extra.IMSAK), winter)
        assertTrue(PrayerCalculator.extrasFor(LocalDate.of(2026, 6, 21), 78.0, 15.0).isEmpty())
    }

    @Test fun setelahIsyaBerikutnyaSubuhBesok() {
        val isya = PrayerCalculator.timesFor(day, lat, lon).last()
        val next = PrayerCalculator.nextAfter(isya.millis, lat, lon, jakarta)!!
        assertEquals(Prayer.FAJR, next.prayer)
        assertEquals(day.plusDays(1), Instant.ofEpochMilli(next.millis).atZone(jakarta).toLocalDate())
    }

    @Test fun rantaiAlarmSetahunLimaKaliSehari() {
        var t = day.atStartOfDay(jakarta).toInstant().toEpochMilli()
        repeat(365 * 5) { i ->
            val next = PrayerCalculator.nextAfter(t, lat, lon, jakarta)!!
            assertEquals(Prayer.entries[i % 5], next.prayer)
            t = next.millis
        }
    }

    @Test fun arahKiblat() {
        assertEquals(295.1, PrayerCalculator.qiblaBearing(-6.2, 106.8), 0.3) // Jakarta
        assertEquals(119.0, PrayerCalculator.qiblaBearing(51.5, -0.13), 0.5) // London
    }

    @Test fun lintangTinggi() {
        assertEquals(5, PrayerCalculator.timesFor(LocalDate.of(2026, 6, 21), 55.0, 0.0).size)
        assertTrue(PrayerCalculator.timesFor(LocalDate.of(2026, 6, 21), 78.0, 15.0).isEmpty())
    }
}

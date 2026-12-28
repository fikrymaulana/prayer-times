package id.jadwalshalat

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.*

enum class Prayer(val label: String) {
    FAJR("Fajr"), DHUHR("Dhuhr"), ASR("Asr"), MAGHRIB("Maghrib"), ISHA("Isha")
}

data class PrayerTime(val prayer: Prayer, val millis: Long)

/** Waktu di luar shalat wajib. */
enum class Extra(val label: String) { TAHAJUD("Tahajud"), IMSAK("Imsak"), DHUHA("Dhuha") }

data class ExtraTime(val extra: Extra, val millis: Long)

/** Kriteria Kemenag RI: Subuh 20°, Isya 18°, Ashar bayangan 1x (Syafi'i), ihtiyat 2 menit. */
object PrayerCalculator {
    private const val FAJR_ANGLE = 20.0
    private const val ISHA_ANGLE = 18.0
    private const val HORIZON_ANGLE = 0.8333
    private const val IHTIYAT_MINUTES = 2
    private const val IMSAK_MINUTES = 10
    private const val DHUHA_ANGLE = 4.5

    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    /** Kosong bila matahari tidak terbit atau tidak terbenam pada tanggal itu (daerah kutub). */
    fun timesFor(date: LocalDate, lat: Double, lon: Double): List<PrayerTime> {
        val dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val noon = 12.0 - lon / 15.0
        fun solve(side: Int, altitude: (Double) -> Double) = solve(dayStart, lat, lon, side, altitude)

        val sunrise = solve(-1) { -HORIZON_ANGLE }
        val sunset = solve(1) { -HORIZON_ANGLE }
        if (sunrise.isNaN() || sunset.isNaN()) return emptyList()

        // Di lintang tinggi fajar/isya astronomis bisa tidak ada; pakai porsi malam (sudut/60).
        val night = 24.0 - (sunset - sunrise)
        val fajr = solve(-1) { -FAJR_ANGLE }.let { if (it.isNaN()) sunrise - night * FAJR_ANGLE / 60 else it }
        val isha = solve(1) { -ISHA_ANGLE }.let { if (it.isNaN()) sunset + night * ISHA_ANGLE / 60 else it }
        val zuhr = noon - sun(dayStart, noon).second
        val asr = solve(1) { decl -> Math.toDegrees(atan(1.0 / (1.0 + tan(Math.toRadians(abs(lat - decl)))))) }

        return listOf(
            Prayer.FAJR to fajr, Prayer.DHUHR to zuhr, Prayer.ASR to asr,
            Prayer.MAGHRIB to sunset, Prayer.ISHA to isha,
        ).filterNot { it.second.isNaN() }.map { (prayer, hours) ->
            PrayerTime(prayer, toMillis(dayStart, hours))
        }
    }

    fun extrasFor(date: LocalDate, lat: Double, lon: Double): List<ExtraTime> {
        val fajr = timesFor(date, lat, lon).find { it.prayer == Prayer.FAJR }?.millis ?: return emptyList()
        val lastMaghrib = timesFor(date.minusDays(1), lat, lon).find { it.prayer == Prayer.MAGHRIB }?.millis
        val dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dhuha = solve(dayStart, lat, lon, -1) { DHUHA_ANGLE }
        return buildList {
            if (lastMaghrib != null) {
                val lastThird = fajr - (fajr - lastMaghrib) / 3
                add(ExtraTime(Extra.TAHAJUD, (lastThird + 59_999) / 60_000 * 60_000))
            }
            add(ExtraTime(Extra.IMSAK, fajr - IMSAK_MINUTES * 60_000L))
            if (!dhuha.isNaN()) add(ExtraTime(Extra.DHUHA, toMillis(dayStart, dhuha)))
        }
    }

    fun nextExtraAfter(
        millis: Long, lat: Double, lon: Double, wanted: Set<Extra>, zone: ZoneId = ZoneId.systemDefault(),
    ): ExtraTime? {
        if (wanted.isEmpty()) return null
        val today = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return (-1L..2L).flatMap { extrasFor(today.plusDays(it), lat, lon) }
            .filter { it.extra in wanted && it.millis > millis }
            .minByOrNull { it.millis }
    }

    /** Waktu di luar shalat wajib yang jatuh di antara shalat [next] dan shalat wajib sebelumnya. */
    fun extrasBefore(
        next: PrayerTime, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault(),
    ): List<ExtraTime> {
        val previous = prayerBefore(next, lat, lon, zone) ?: return emptyList()
        val date = java.time.Instant.ofEpochMilli(next.millis).atZone(zone).toLocalDate()
        return (-1L..1L).flatMap { extrasFor(date.plusDays(it), lat, lon) }
            .filter { it.millis > previous.millis && it.millis < next.millis }.sortedBy { it.millis }
    }

    /** Shalat wajib tepat sebelum [next]. */
    fun prayerBefore(
        next: PrayerTime, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault(),
    ): PrayerTime? {
        val date = java.time.Instant.ofEpochMilli(next.millis).atZone(zone).toLocalDate()
        return (-1L..1L).flatMap { timesFor(date.plusDays(it), lat, lon) }
            .filter { it.millis < next.millis }.maxByOrNull { it.millis }
    }

    fun nextAfter(millis: Long, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): PrayerTime? {
        val today = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return (-1L..2L).flatMap { timesFor(today.plusDays(it), lat, lon) }
            .filter { it.millis > millis }
            .minByOrNull { it.millis }
    }

    /** Arah lingkaran besar ke Ka'bah, derajat searah jarum jam dari utara sejati. */
    fun qiblaBearing(lat: Double, lon: Double): Double {
        val dLon = KAABA_LON - lon
        val y = sind(dLon) * cosd(KAABA_LAT)
        val x = cosd(lat) * sind(KAABA_LAT) - sind(lat) * cosd(KAABA_LAT) * cosd(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /**
     * Jam UTC saat matahari mencapai ketinggian tertentu, NaN bila tidak pernah.
     * side: -1 sebelum zawal, +1 sesudahnya. Diulang karena posisi matahari berubah sepanjang hari.
     */
    private fun solve(dayStart: Long, lat: Double, lon: Double, side: Int, altitude: (Double) -> Double): Double {
        val noon = 12.0 - lon / 15.0
        var t = noon + side * 6
        repeat(4) {
            val (decl, eqt) = sun(dayStart, t)
            val cosH = (sind(altitude(decl)) - sind(lat) * sind(decl)) / (cosd(lat) * cosd(decl))
            if (cosH < -1 || cosH > 1) return Double.NaN
            t = noon - eqt + side * Math.toDegrees(acos(cosH)) / 15.0
        }
        return t
    }

    private fun toMillis(dayStart: Long, hours: Double) =
        dayStart + (ceil(hours * 60).toLong() + IHTIYAT_MINUTES) * 60_000

    /** Deklinasi matahari (derajat) dan persamaan waktu (jam). */
    private fun sun(dayStart: Long, hoursUtc: Double): Pair<Double, Double> {
        val d = dayStart / 86_400_000.0 + 2440587.5 + hoursUtc / 24 - 2451545.0
        val g = 357.529 + 0.98560028 * d
        val q = 280.459 + 0.98564736 * d
        val l = q + 1.915 * sind(g) + 0.020 * sind(2 * g)
        val e = 23.439 - 0.00000036 * d
        val ra = Math.toDegrees(atan2(cosd(e) * sind(l), cosd(l))) / 15
        val eqt = (q / 15 - ra).mod(24.0).let { if (it > 12) it - 24 else it }
        return Math.toDegrees(asin(sind(e) * sind(l))) to eqt
    }

    private fun sind(deg: Double) = sin(Math.toRadians(deg))
    private fun cosd(deg: Double) = cos(Math.toRadians(deg))
}

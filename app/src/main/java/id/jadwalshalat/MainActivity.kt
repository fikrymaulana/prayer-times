package id.jadwalshalat

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : Activity(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            renderTimes()
            if (tab == Tab.HIJRI) hijri.render()
            handler.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }

    private lateinit var locations: LocationManager
    private lateinit var sensors: SensorManager
    private val rotation: Sensor? by lazy { sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    private val compass by lazy { findViewById<CompassView>(R.id.compass) }
    private val compassText by lazy { findViewById<TextView>(R.id.compass_text) }
    private val compassHint by lazy { findViewById<TextView>(R.id.compass_hint) }

    private val regular by lazy { resources.getFont(R.font.barlow_regular) }
    private val medium by lazy { resources.getFont(R.font.barlow_medium) }

    private var place: Place? = null
    private var declination = 0f
    private var headingX = 0.0
    private var headingY = 0.0
    private var locating = false
    private var resumed = false
    private var tab = Tab.PRAYER
    private lateinit var hijri: HijriScreen

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.main)
        locations = getSystemService(LocationManager::class.java)
        sensors = getSystemService(SensorManager::class.java)
        Notifier.createChannel(this)
        findViewById<View>(R.id.refresh).setOnClickListener {
            if (hasLocationPermission()) locate() else askLocationPermission()
        }
        hijri = HijriScreen(findViewById(R.id.screen_hijri), onCorrected = ::renderTimes)
        Tab.entries.forEach { item -> findViewById<View>(item.button).setOnClickListener { showTab(item) } }
        findViewById<View>(R.id.date_row).setOnClickListener { showTab(Tab.HIJRI) }
        showTab(Tab.entries[state?.getInt(STATE_TAB) ?: 0])
        setPlace(Place.load(this))

        val missing = buildList {
            if (!hasLocationPermission()) {
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty() && state == null) requestPermissions(missing.toTypedArray(), 0)
    }

    override fun onResume() {
        super.onResume()
        // Alarm dan widget bisa hilang tanpa siaran sistem, misalnya di Xiaomi dengan Autostart mati.
        Scheduler.scheduleNext(this)
        handler.post(tick)
        renderWarning()
        resumed = true
        updateSensor()
        if (hasLocationPermission()) locate()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
        resumed = false
        updateSensor()
        locations.removeUpdates(locationListener)
        locating = false
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        renderPlaceName()
        renderWarning()
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt(STATE_TAB, tab.ordinal)
    }

    private fun showTab(value: Tab) {
        tab = value
        Tab.entries.forEach {
            findViewById<View>(it.screen).visibility = if (it == value) View.VISIBLE else View.GONE
            findViewById<View>(it.button).isSelected = it == value
        }
        if (value == Tab.HIJRI) hijri.showCurrentMonth()
        updateSensor()
    }

    /** Sensor kompas hanya menyala saat layar kiblat terlihat. */
    private fun updateSensor() {
        sensors.unregisterListener(this)
        if (resumed && tab == Tab.QIBLA) {
            headingX = 0.0
            headingY = 0.0
            rotation?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
    }

    // region Lokasi

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission() = granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun askLocationPermission() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 0
            )
        } else {
            // Sudah ditolak permanen: dialog sistem tidak akan muncul lagi.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    // Metode kosong wajib ada: di bawah API 30 sistem memanggilnya tanpa implementasi bawaan.
    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            locations.removeUpdates(this)
            locating = false
            accept(location)
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    @SuppressLint("MissingPermission")
    private fun locate() {
        if (locating) return
        val providers = locations.getProviders(true).filter {
            it != LocationManager.PASSIVE_PROVIDER &&
                (it != LocationManager.GPS_PROVIDER || granted(Manifest.permission.ACCESS_FINE_LOCATION))
        }
        providers.mapNotNull { locations.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let(::accept)
        if (providers.isNotEmpty()) {
            locating = true
            providers.forEach { locations.requestLocationUpdates(it, 0, 0f, locationListener, mainLooper) }
        }
        renderPlaceName()
    }

    private fun accept(location: Location) {
        val old = place
        val moved = old == null || FloatArray(1).also {
            Location.distanceBetween(old.lat, old.lon, location.latitude, location.longitude, it)
        }[0] > 1000
        if (!moved && old?.name != null) return renderPlaceName()

        val fresh = Place(location.latitude, location.longitude, old?.name.takeUnless { moved })
        fresh.save(this)
        setPlace(fresh)
        Scheduler.scheduleNext(this)
        thread {
            @Suppress("DEPRECATION")
            val address = runCatching {
                Geocoder(this, Locale.forLanguageTag("id-ID")).getFromLocation(fresh.lat, fresh.lon, 1)?.firstOrNull()
            }.getOrNull()
            val name = address?.run { subAdminArea ?: locality ?: adminArea } ?: return@thread
            runOnUiThread {
                if (place?.lat == fresh.lat && place?.lon == fresh.lon) {
                    fresh.copy(name = name).also { it.save(this); setPlace(it) }
                }
            }
        }
    }

    private fun setPlace(value: Place?) {
        place = value
        if (value != null) {
            declination = GeomagneticField(
                value.lat.toFloat(), value.lon.toFloat(), 0f, System.currentTimeMillis()
            ).declination
            compass.qibla = PrayerCalculator.qiblaBearing(value.lat, value.lon).toFloat()
        }
        renderPlaceName()
        renderTimes()
        renderBearing()
        renderCompass()
    }

    // endregion

    // region Tampilan

    private fun renderPlaceName() {
        val p = place
        findViewById<TextView>(R.id.place).text = when {
            p != null -> p.name ?: String.format(Locale.ROOT, "%.2f, %.2f", p.lat, p.lon)
            !hasLocationPermission() -> getString(R.string.need_permission)
            locating -> getString(R.string.locating)
            else -> getString(R.string.location_off)
        }
    }

    private fun renderTimes() {
        val p = place
        val now = System.currentTimeMillis()
        val next = p?.let { PrayerCalculator.nextAfter(now, it.lat, it.lon) }
        findViewById<TextView>(R.id.next_name).text = next?.prayer?.label ?: getString(R.string.no_schedule)
        findViewById<TextView>(R.id.next_time).text = next?.let { Notifier.clock(it.millis) }.orEmpty()
        findViewById<TextView>(R.id.next_in).text = next?.let { remaining(it.millis - now) }.orEmpty()

        val list = findViewById<LinearLayout>(R.id.times)
        val today = LocalDate.now()
        fun timesOn(date: LocalDate) = p?.let { PrayerCalculator.timesFor(date, it.lat, it.lon) }.orEmpty()
        val todayTimes = timesOn(today)
        findViewById<SunArcView>(R.id.arc).show(todayTimes, now)

        // Hari Hijriyah berganti saat Maghrib.
        val afterMaghrib = todayTimes.any { it.prayer == Prayer.MAGHRIB && it.millis <= now }
        val hijriToday = HijriCalendar.on(today.plusDays(if (afterMaghrib) 1 else 0), HijriCorrection.get(this)).label
        findViewById<TextView>(R.id.hijri_date).text = hijriToday

        // Setelah Isya daftar beralih ke jadwal besok.
        val date = next?.let { Instant.ofEpochMilli(it.millis).atZone(ZoneId.systemDefault()).toLocalDate() } ?: today
        val times = timesOn(date)
        findViewById<TextView>(R.id.date).text = listOf(
            getString(if (date == today) R.string.today else R.string.tomorrow),
            date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)),
        ).joinToString(", ")
        findViewById<View>(R.id.date_row).contentDescription =
            listOf(hijriToday, findViewById<TextView>(R.id.date).text, getString(R.string.open_hijri)).joinToString(". ")
        val extras = p?.let { PrayerCalculator.extrasFor(date, it.lat, it.lon) }.orEmpty()
        val rows = (times.map { Row(it.prayer.label, it.millis, isNext = it == next) } +
            extras.map { Row(it.extra.label, it.millis, extra = it.extra) }).sortedBy { it.millis }
        if (list.childCount != rows.size) {
            list.removeAllViews()
            repeat(rows.size) { layoutInflater.inflate(R.layout.row, list) }
        }
        val reminders = ExtraReminders.enabled(this)
        rows.forEachIndexed { i, item ->
            val row = list.getChildAt(i)
            if (item.isNext) row.setBackgroundResource(R.drawable.bg_row_next) else row.background = null
            val past = item.millis <= now
            val color = getColor(
                when {
                    item.isNext -> R.color.accent
                    item.extra != null -> if (past) R.color.extra_past else R.color.extra
                    else -> if (past) R.color.muted else R.color.ink
                }
            )
            fun fill(id: Int, value: String, size: Float) = row.findViewById<TextView>(id).apply {
                text = value
                textSize = size
                setTextColor(color)
                typeface = if (item.isNext) medium else regular
            }
            fill(R.id.name, item.label, if (item.extra != null) 18f else 20f)
            fill(R.id.time, Notifier.clock(item.millis), if (item.extra != null) 18f else 22f)
            renderBell(row, item, color, item.extra in reminders)
        }
    }

    /** Baris di luar shalat wajib bisa diketuk untuk menyalakan atau mematikan pengingatnya. */
    private fun renderBell(row: View, item: Row, color: Int, on: Boolean) {
        val bell = row.findViewById<ImageView>(R.id.bell)
        val extra = item.extra
        if (extra == null) {
            bell.visibility = View.GONE
            row.setOnClickListener(null)
            row.isClickable = false
            row.contentDescription = null
            return
        }
        bell.visibility = View.VISIBLE
        bell.setImageResource(if (on) R.drawable.ic_bell_on else R.drawable.ic_bell_off)
        bell.imageTintList = ColorStateList.valueOf(color)
        row.setBackgroundResource(R.drawable.bg_row_tap)
        val state = getString(if (on) R.string.reminder_on else R.string.reminder_off, item.label)
        row.contentDescription = "${item.label}, ${Notifier.clock(item.millis)}. $state"
        row.setOnClickListener {
            ExtraReminders.set(this, extra, !on)
            renderTimes()
            val message = getString(if (on) R.string.reminder_off else R.string.reminder_on, item.label)
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private class Row(
        val label: String, val millis: Long, val isNext: Boolean = false, val extra: Extra? = null,
    )

    private fun remaining(millis: Long): String {
        val minutes = (millis + 59_999) / 60_000
        val hours = minutes / 60
        return when {
            hours == 0L -> getString(R.string.in_minutes, minutes)
            minutes % 60 == 0L -> getString(R.string.in_hours, hours)
            else -> getString(R.string.in_hours_minutes, hours, minutes % 60)
        }
    }

    /** Satu-satunya peringatan: hal yang membuat notifikasi tidak sampai. */
    @SuppressLint("BatteryLife")
    private fun renderWarning() {
        val view = findViewById<TextView>(R.id.warning)
        val (message, intent) = when {
            !Notifier.isEnabled(this) -> R.string.warn_notifications to
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            !getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName) ->
                R.string.warn_battery to
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri())
            else -> { view.visibility = View.GONE; return }
        }
        view.visibility = View.VISIBLE
        view.setText(message)
        view.setOnClickListener { startActivity(intent) }
    }

    private fun packageUri() = Uri.fromParts("package", packageName, null)

    // endregion

    // region Kiblat

    override fun onSensorChanged(event: SensorEvent) {
        val matrix = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val azimuth = SensorManager.getOrientation(matrix, FloatArray(3))[0].toDouble()
        // Rata-rata pada sin/cos agar tidak melompat di batas 359°/0°.
        val weight = if (headingX == 0.0 && headingY == 0.0) 1.0 else 0.2
        headingX += weight * (cos(azimuth) - headingX)
        headingY += weight * (sin(azimuth) - headingY)
        val degrees = Math.toDegrees(atan2(headingY, headingX)).toFloat()
        compass.heading = (degrees + declination + 360) % 360
        renderCompass()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        compassHint.setText(
            if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) R.string.calibrate else R.string.hold_flat
        )
    }

    private fun renderCompass() {
        val qibla = compass.qibla
        val heading = compass.heading
        if (rotation == null) compassHint.setText(R.string.no_compass)
        val turn = if (qibla != null && heading != null) (qibla - heading + 540) % 360 - 180 else null
        compass.aligned = turn != null && abs(turn) <= 3
        val label = when {
            qibla == null -> getString(R.string.qibla_unknown)
            turn == null -> getString(R.string.tab_qibla)
            compass.aligned -> getString(R.string.qibla_aligned)
            turn > 0 -> getString(R.string.turn_right, turn.roundToInt())
            else -> getString(R.string.turn_left, -turn.roundToInt())
        }
        if (compassText.text.toString() != label) compassText.text = label
    }

    private fun renderBearing() {
        val bearing = compass.qibla?.roundToInt()
        val name = place?.name
        findViewById<TextView>(R.id.qibla_detail).text = when {
            bearing == null -> ""
            name == null -> getString(R.string.qibla_bearing, bearing)
            else -> getString(R.string.qibla_from_place, bearing, name)
        }
    }

    // endregion

    private enum class Tab(val button: Int, val screen: Int) {
        PRAYER(R.id.tab_prayer, R.id.screen_prayer),
        HIJRI(R.id.tab_hijri, R.id.screen_hijri),
        QIBLA(R.id.tab_qibla, R.id.screen_qibla),
    }

    private companion object { const val STATE_TAB = "tab" }
}

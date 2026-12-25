package id.jadwalshalat

import android.content.Context

/** Lokasi terakhir, disimpan agar jadwal tetap berjalan tanpa membuka aplikasi. */
data class Place(val lat: Double, val lon: Double, val name: String?) {
    fun save(context: Context) = prefs(context).edit()
        .putString("lat", lat.toString()).putString("lon", lon.toString()).putString("name", name).apply()

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("place", Context.MODE_PRIVATE)

        fun load(context: Context): Place? = prefs(context).run {
            val lat = getString("lat", null)?.toDoubleOrNull() ?: return null
            val lon = getString("lon", null)?.toDoubleOrNull() ?: return null
            Place(lat, lon, getString("name", null))
        }
    }
}

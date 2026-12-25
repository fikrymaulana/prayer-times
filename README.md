# Prayer & Qibla

Aplikasi Android: notifikasi lima waktu shalat (banner dan getar, tanpa suara) dan penunjuk arah kiblat, di dua layar terpisah. Antarmuka berbahasa Inggris.

- Perhitungan di ponsel: kriteria Kemenag (Subuh 20°, Isya 18°, Ashar Syafi'i, ihtiyat 2 menit).
- Lokasi diperbarui setiap kali aplikasi dibuka, lalu disimpan untuk menjadwalkan notifikasi.
- Android 8.0 ke atas.

Build dan pasang (butuh JDK 17+ dan Android SDK 36):

    ./gradlew testDebugUnitTest assembleRelease
    adb install -r app/build/outputs/apk/release/app-release.apk

Uji notifikasi di build debug:

    adb shell am broadcast -n id.jadwalshalat/.TestAlarmReceiver --ei seconds 15

Build release memakai kunci debug. Ganti dengan keystore sendiri sebelum dipublikasikan.

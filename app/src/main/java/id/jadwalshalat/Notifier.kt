package id.jadwalshalat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Notifier {
    private const val CHANNEL = "prayer_times"
    /** Kanal versi awal, yang getarnya diatur sistem. Getar kanal tidak bisa diubah setelah dibuat. */
    private const val OLD_CHANNEL = "waktu_shalat"
    private const val ID = 1
    private val VIBRATION = longArrayOf(0, 500, 250, 500)
    val VIBRATION_MILLIS = VIBRATION.sum()

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL, context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(false) // aplikasi bergetar sendiri, lihat vibrate()
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        manager(context).createNotificationChannel(channel)
        manager(context).deleteNotificationChannel(OLD_CHANNEL)
    }

    fun isEnabled(context: Context) = manager(context).areNotificationsEnabled() &&
        manager(context).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun show(context: Context, time: PrayerTime) {
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val place = Place.load(context)?.name
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.accent))
            .setContentTitle(context.getString(R.string.notification_title, time.prayer.label))
            .setContentText(listOfNotNull(clock(time.millis), place).joinToString(", "))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setWhen(time.millis)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        manager(context).notify(ID, notification)
    }

    /**
     * Bergetar sebagai alarm supaya tetap terasa saat ponsel senyap; getar notifikasi biasa ditahan sistem.
     * Tetap diam bila notifikasi dimatikan atau Do Not Disturb aktif.
     */
    fun vibrate(context: Context): Boolean {
        val doNotDisturb = manager(context).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        if (doNotDisturb || !isEnabled(context)) return false
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java).vibrate(
            VibrationEffect.createWaveform(VIBRATION, -1),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
        return true
    }

    fun clock(millis: Long): String = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(millis))

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}

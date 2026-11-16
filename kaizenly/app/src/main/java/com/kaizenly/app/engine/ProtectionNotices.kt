package com.kaizenly.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kaizenly.app.MainActivity
import com.kaizenly.app.R
import com.kaizenly.app.core.Permissions

/**
 * Verified: blockit's `androidx.emoji2/text/x.M()` and `.N()`.
 *
 *  - `M()` "Block protection disabled" — accessibility is off, so nothing enforces the block.
 *  - `N()` "The lock is not protected" — accessibility claims to be on but the system is not
 *    running the service; blockit calls this from `AutoSessionReceiver` and the tick guard.
 *
 * Both open the accessibility settings screen, because that is the only thing that fixes them.
 */
object ProtectionNotices {

    private const val CHANNEL = "kaizenly_protection"
    private const val ID_DISABLED = 4214
    private const val ID_STUCK = 4215

    fun notifyDisabled(context: Context) =
        post(context, ID_DISABLED, R.string.notif_protection_off_title, R.string.notif_protection_off_text)

    fun notifyStuck(context: Context) =
        post(context, ID_STUCK, R.string.notif_protection_stuck_title, R.string.notif_protection_stuck_text)

    fun clear(context: Context) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.cancel(ID_DISABLED)
            nm.cancel(ID_STUCK)
        } catch (_: Throwable) {
        }
    }

    private fun post(context: Context, id: Int, titleRes: Int, textRes: Int) {
        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL,
                        context.getString(R.string.notif_protection_channel),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notif_protection_channel_desc)
                    }
                )
            }
            val settings = PendingIntent.getActivity(
                context,
                0,
                Permissions.accessibilityIntent()
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val open = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_kaizenly)
                .setContentTitle(context.getString(titleRes))
                .setContentText(context.getString(textRes))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(textRes)))
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.notif_protection_action), settings)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .build()
            nm.notify(id, notification)
        } catch (_: Throwable) {
        }
    }
}

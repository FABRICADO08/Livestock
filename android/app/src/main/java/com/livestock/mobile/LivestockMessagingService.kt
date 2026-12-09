package com.livestock.mobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class LivestockMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        if (FirebaseAuth.getInstance().currentUser == null) return
        FirebaseFunctions.getInstance()
            .getHttpsCallable("registerMyFcmToken")
            .call(mapOf("token" to token, "platform" to "android"))
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: "Livestock reminder"
        val body = message.notification?.body ?: "You have a new farm notification."
        showNotification(title, body, message.data["targetPath"].orEmpty())
    }

    private fun showNotification(title: String, body: String, targetPath: String) {
        val channelId = "livestock_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Livestock reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Health, medication and farm reminders" }
            )
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notificationTargetPath", targetPath)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            targetPath.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(targetPath.hashCode(), notification)
        }
    }
}

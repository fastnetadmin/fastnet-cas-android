package cam.fastnet.cas

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.net.URL

class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Push.send(token, "add")
    }

    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val d = message.data
        val title = d["title"] ?: message.notification?.title ?: "FastNet CAS"
        val body = d["body"] ?: message.notification?.body ?: ""
        val url = d["url"] ?: "app.php"
        val channel = "fastnet_alerts"

        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(channel, "FastNet alerts", NotificationManager.IMPORTANCE_HIGH))
        }

        val open = Intent(this, MainActivity::class.java)
            .putExtra("url", url)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val id = d["tag"]?.hashCode() ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val pi = PendingIntent.getActivity(this, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val b = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat_wifi)
            .setColor(Color.parseColor("#0F7A4C"))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)

        d["icon"]?.let { icon ->
            try {
                URL(MainActivity.resolve(icon)).openStream().use { s -> b.setLargeIcon(BitmapFactory.decodeStream(s)) }
            } catch (_: Exception) { }
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(this).notify(id, b.build())
    }
}

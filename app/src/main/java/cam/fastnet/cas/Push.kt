package cam.fastnet.cas

import android.content.Context
import android.webkit.CookieManager
import com.google.firebase.messaging.FirebaseMessaging
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/** Tells CAS which phone (Firebase token) belongs to the signed-in account. */
object Push {
    private const val ENDPOINT = MainActivity.BASE + "fcm_register.php"
    @Volatile private var sentFor: String? = null

    fun register(ctx: Context) {
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> send(token, "add") }
        } catch (_: Exception) { }
    }

    fun signedOut(ctx: Context) {
        sentFor = null
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> send(token, "remove") }
        } catch (_: Exception) { }
    }

    fun send(token: String, action: String) {
        if (action == "add" && sentFor == token) return
        val cookie = CookieManager.getInstance().getCookie(MainActivity.BASE) ?: ""
        thread {
            try {
                val c = URL(ENDPOINT).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 15000
                c.readTimeout = 15000
                c.setRequestProperty("Cookie", cookie)
                c.setRequestProperty("X-FastNet-App", "1")
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val body = "action=$action&token=" + URLEncoder.encode(token, "UTF-8")
                c.outputStream.use { it.write(body.toByteArray()) }
                val ok = c.responseCode == 200 && c.inputStream.bufferedReader().readText().contains("\"ok\":true")
                if (ok && action == "add") sentFor = token
                c.disconnect()
            } catch (_: Exception) { }
        }
    }
}

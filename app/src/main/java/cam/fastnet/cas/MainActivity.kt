package cam.fastnet.cas

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {

    companion object {
        const val HOST = "fastnet.cam"
        const val BASE = "https://fastnet.cam/cas/"
        const val HOME = BASE + "app.php"
        fun resolve(u: String?): String = when {
            u.isNullOrBlank() -> HOME
            u.startsWith("https://") -> u
            u.startsWith("/") -> "https://$HOST$u"
            else -> BASE + u
        }
    }

    private lateinit var web: WebView
    private lateinit var swipe: SwipeRefreshLayout

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        swipe = SwipeRefreshLayout(this)
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#0F7A4C"))
        swipe.addView(web)
        swipe.setColorSchemeColors(Color.parseColor("#0F7A4C"))
        setContentView(swipe)

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(web, false)
        // tells CAS this is the installed app: stay signed in, no auto sign-out, app home screen
        cookies.setCookie(BASE, "fn_app=1; Path=/cas/; Max-Age=31536000; Secure")

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            userAgentString = "$userAgentString FastNetCAS-Android/${BuildConfig.VERSION_NAME}"
        }

        // lets CAS pages open Android's print screen (print or "Save as PDF"), e.g. the voucher print sheet
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun print() {
                runOnUiThread {
                    val pm = getSystemService(PRINT_SERVICE) as PrintManager
                    val name = "FastNet vouchers"
                    pm.print(name, web.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
                }
            }
        }, "FastNetApp")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if ((u.scheme == "https" || u.scheme == "http") && (u.host == HOST || u.host == "www.$HOST")) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, u))   // WhatsApp, phone, mail, other sites
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "No app can open this link.", Toast.LENGTH_SHORT).show()
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                swipe.isRefreshing = false
                cookies.flush()
                val path = Uri.parse(url).path ?: ""
                if (path == "/cas/" || path.endsWith("/index.php") || path.endsWith("/logout.php")) Push.signedOut(this@MainActivity)
                else if (path.startsWith("/cas/")) Push.register(this@MainActivity)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) view.loadUrl("file:///android_asset/offline.html")
            }
        }
        web.webChromeClient = WebChromeClient()

        swipe.setOnRefreshListener { web.reload() }
        swipe.setOnChildScrollUpCallback { _, _ -> web.scrollY > 0 }

        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val req = DownloadManager.Request(Uri.parse(url))
                    .addRequestHeader("Cookie", cookies.getCookie(url) ?: "")
                    .addRequestHeader("User-Agent", userAgent)
                    .setMimeType(mimeType)
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                Toast.makeText(this, "Downloading $name…", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })

        if (savedInstanceState != null) web.restoreState(savedInstanceState)
        else web.loadUrl(resolve(intent?.getStringExtra("url")))

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("url")?.let { web.loadUrl(resolve(it)) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}

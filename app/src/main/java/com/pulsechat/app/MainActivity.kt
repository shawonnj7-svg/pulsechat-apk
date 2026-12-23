package com.pulsechat.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.webkit.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private var pageLoaded = false
    private var pendingActionIntent: Intent? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        requestAppPermissions()

        web = WebView(this)
        setContentView(web)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            javaScriptCanOpenWindowsAutomatically = true
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }
        }

        web.addJavascriptInterface(NativeBridge(), "PulseNative")
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pageLoaded = true
                dispatchCallAction(pendingActionIntent ?: intent)
                pendingActionIntent = null
            }
        }

        web.clearCache(true)
        web.loadUrl("https://shawonnj7-svg.github.io/pulsechat/")

        fetchFcmToken()
        pendingActionIntent = intent
    }

    private fun fetchFcmToken() {
        try {
            FirebaseApp.initializeApp(this)
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    getSharedPreferences("pulsechat", MODE_PRIVATE).edit()
                        .putString("fcm_token", token)
                        .putString("fcm_error", "")
                        .apply()
                    if (::web.isInitialized) web.post {
                        web.evaluateJavascript(
                            "window.dispatchEvent(new CustomEvent('pulse-native-token-ready',{detail:{token:'$token'}}));",
                            null
                        )
                    }
                }
                .addOnFailureListener { e ->
                    val errMsg = e.localizedMessage ?: e.javaClass.simpleName
                    getSharedPreferences("pulsechat", MODE_PRIVATE).edit()
                        .putString("fcm_error", errMsg)
                        .apply()
                }
        } catch (e: Exception) {
            getSharedPreferences("pulsechat", MODE_PRIVATE).edit()
                .putString("fcm_error", e.localizedMessage ?: "Init error")
                .apply()
        }
    }

    private fun requestAppPermissions() {
        val needed = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 20)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingActionIntent = intent
        if (::web.isInitialized && pageLoaded) {
            dispatchCallAction(intent)
            pendingActionIntent = null
        }
    }

    private fun dispatchCallAction(source: Intent?) {
        val callId = source?.getStringExtra("callId") ?: return
        val action = source.getStringExtra("call_action") ?: "open"

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(callId.hashCode())

        val jsAction = action.replace("\\", "").replace("'", "")
        val jsId = callId.replace("\\", "").replace("'", "")
        web.post {
            web.evaluateJavascript(
                "window.dispatchEvent(new CustomEvent('pulse-native-call-action',{detail:{action:'$jsAction',callId:'$jsId'}}));",
                null
            )
        }
        source.removeExtra("callId")
        source.removeExtra("call_action")
    }

    inner class NativeBridge {
        @JavascriptInterface
        fun getFcmToken(): String = getSharedPreferences("pulsechat", MODE_PRIVATE).getString("fcm_token", "") ?: ""

        @JavascriptInterface
        fun getFcmError(): String = getSharedPreferences("pulsechat", MODE_PRIVATE).getString("fcm_error", "") ?: ""

        @JavascriptInterface
        fun refreshToken() { runOnUiThread { fetchFcmToken() } }

        @JavascriptInterface
        fun platform(): String = "android-native"
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}

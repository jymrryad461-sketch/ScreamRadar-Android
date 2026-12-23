package com.screamradar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorDetailsText: TextView
    private lateinit var retryButton: Button
    private var isShowingErrorPage = false

    // ScreamRadar // ضع هنا رابط واجهة من Google AI Studio المنشورة
    private val appUrl = "https://screamradar.ai.studio"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestAudioPermissionIfNeeded()

        val rootLayout = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#111111"))
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.userAgentString = settings.userAgentString.replace("; wv", "")

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (url != null && !url.startsWith("data:text/html")) {
                        errorOverlay.visibility = View.GONE
                    }
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null && !url.startsWith("data:text/html")) {
                        isShowingErrorPage = false
                        errorOverlay.visibility = View.GONE
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame && !isShowingErrorPage) {
                        isShowingErrorPage = true
                        val errorCode = error.errorCode
                        val description = error.description?.toString() ?: "Network error"
                        errorDetailsText.text = "$description ($errorCode)"
                        errorOverlay.visibility = View.VISIBLE
                        errorOverlay.bringToFront()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onReceivedError(
                    view: WebView,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?
                ) {
                    super.onReceivedError(view, errorCode, description, failingUrl)
                    if (failingUrl == null || failingUrl == appUrl || failingUrl.startsWith(appUrl)) {
                        isShowingErrorPage = true
                        errorDetailsText.text = "${description ?: "Network error"} ($errorCode)"
                        errorOverlay.visibility = View.VISIBLE
                        errorOverlay.bringToFront()
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    runOnUiThread {
                        val hasAudioPerm = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        val grantedResources = req.resources.filter { res ->
                            res == PermissionRequest.RESOURCE_AUDIO_CAPTURE && hasAudioPerm
                        }.toTypedArray()

                        if (grantedResources.isNotEmpty()) {
                            req.grant(grantedResources)
                        } else {
                            req.deny()
                            if (!hasAudioPerm) {
                                requestAudioPermissionIfNeeded()
                            }
                        }
                    }
                }
            }

            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            loadUrl(appUrl)
        }

        errorOverlay = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#111111"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val titleText = TextView(this).apply {
            text = "تعذر تحميل ScreamRadar"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
        }

        val subtitleText = TextView(this).apply {
            text = "تحقق من استقرار الإنترنت أو DNS ثم أعد المحاولة."
            setTextColor(Color.parseColor("#D1D5DB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }

        errorDetailsText = TextView(this).apply {
            setTextColor(Color.parseColor("#FF6B6B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_LTR
            setPadding(0, dp(10), 0, dp(20))
        }

        retryButton = Button(this).apply {
            text = "إعادة المحاولة"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            isAllCaps = false
            setPadding(dp(28), dp(12), dp(28), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#E11D48"))
            }
            setOnClickListener {
                retryButton.isEnabled = false
                errorDetailsText.text = "جاري إعادة المحاولة..."
                isShowingErrorPage = false
                webView.stopLoading()
                webView.clearCache(false)
                webView.loadUrl(appUrl)
                retryButton.postDelayed({ retryButton.isEnabled = true }, 1200)
            }
        }

        errorOverlay.addView(titleText)
        errorOverlay.addView(subtitleText)
        errorOverlay.addView(errorDetailsText)
        errorOverlay.addView(retryButton)

        rootLayout.addView(webView)
        rootLayout.addView(errorOverlay)
        setContentView(rootLayout)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted && ::webView.isInitialized) {
                isShowingErrorPage = false
                errorOverlay.visibility = View.GONE
                webView.loadUrl(appUrl)
            }
        }
    }

    private fun requestAudioPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                101
            )
        }
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun retryLoad() {
            runOnUiThread {
                isShowingErrorPage = false
                errorOverlay.visibility = View.GONE
                webView.stopLoading()
                webView.clearCache(false)
                webView.loadUrl(appUrl)
            }
        }

        @JavascriptInterface
        fun requestOverlayPermission() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    !Settings.canDrawOverlays(this@MainActivity)
                ) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        }

        @JavascriptInterface
        fun showOverlayComment(message: String, lang: String) {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    !Settings.canDrawOverlays(this@MainActivity)
                ) {
                    requestOverlayPermission()
                    return@runOnUiThread
                }

                val serviceIntent = Intent(this@MainActivity, OverlayService::class.java).apply {
                    putExtra(OverlayService.EXTRA_MESSAGE, message)
                    putExtra(OverlayService.EXTRA_LANG, lang)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}

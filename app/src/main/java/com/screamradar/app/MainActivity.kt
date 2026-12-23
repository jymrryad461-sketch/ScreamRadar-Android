package com.screamradar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var isShowingErrorPage = false

    // ScreamRadar // ضع هنا رابط واجهة من Google AI Studio المنشورة
    private val appUrl = "https://screamradar.ai.studio"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestAudioPermissionIfNeeded()

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.userAgentString = settings.userAgentString.replace("; wv", "")

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null && !url.startsWith("data:text/html")) {
                        isShowingErrorPage = false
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
                        val html = """
                            <!doctype html>
                            <html lang="ar" dir="rtl">
                            <head>
                              <meta charset="utf-8">
                              <meta name="viewport" content="width=device-width, initial-scale=1">
                              <style>
                                body { background:#111; color:#fff; font-family:sans-serif; display:flex; flex-direction:column; align-items:center; justify-content:center; min-height:100vh; margin:0; padding:24px; text-align:center; }
                                .code { color:#ff6b6b; font-size:14px; margin-top:8px; direction:ltr; }
                                button { margin-top:20px; padding:12px 24px; font-size:16px; border:0; border-radius:8px; background:#e11d48; color:#fff; }
                              </style>
                            </head>
                            <body>
                              <h2>تعذر تحميل ScreamRadar</h2>
                              <p>تحقق من استقرار الإنترنت أو DNS ثم أعد المحاولة.</p>
                              <div class="code">$description ($errorCode)</div>
                              <button onclick="AndroidBridge.retryLoad()">إعادة المحاولة</button>
                            </body>
                            </html>
                        """.trimIndent()
                        view.loadDataWithBaseURL(appUrl, html, "text/html", "utf-8", appUrl)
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

        setContentView(webView)
    }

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
                webView.stopLoading()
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


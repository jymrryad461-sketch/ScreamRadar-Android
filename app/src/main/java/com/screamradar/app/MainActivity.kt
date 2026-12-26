package com.screamradar.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.ConsoleMessage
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
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorDetailsText: TextView
    private lateinit var retryButton: Button
    private lateinit var radarToggleButton: Button
    private lateinit var langToggleButton: Button
    private lateinit var overlayPermButton: Button
    private var isShowingErrorPage = false
    private var isRadarRunning = false
    private var currentLang = "AR"
    private var pendingPermissionRequest: PermissionRequest? = null

    private val appUrl = "https://screamradar.ai.studio"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        currentLang = AudioCaptureService.getSavedLanguage(this)

        WebView.setWebContentsDebuggingEnabled(true)
        requestRequiredPermissionsIfNeeded()

        val rootLayout = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#111111"))
        }

        val contentColumn = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
        }

        val controlBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        radarToggleButton = Button(this).apply {
            text = "تشغيل الرادار"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#E11D48"))
            }
            setOnClickListener {
                if (isRadarRunning) {
                    stopRadarService()
                } else {
                    startRadarService()
                }
            }
        }

        langToggleButton = Button(this).apply {
            text = currentLang
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#3F3F46"))
            }
            setOnClickListener {
                val nextLang = if (currentLang == "AR") "EN" else "AR"
                applyLanguage(nextLang)
            }
        }

        overlayPermButton = Button(this).apply {
            text = "إذن الظهور"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#27272A"))
            }
            setOnClickListener {
                requestOverlayPermissionIfNeeded()
            }
        }

        controlBar.addView(radarToggleButton)
        controlBar.addView(langToggleButton)
        controlBar.addView(overlayPermButton)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (url != null && !url.startsWith("data:text/html")) {
                        isShowingErrorPage = false
                        errorOverlay.visibility = View.GONE
                    }
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    if (url != null && !url.startsWith("data:text/html")) {
                        errorOverlay.visibility = View.GONE
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) {
                        showErrorOverlay(
                            description = error.description?.toString() ?: "Network error",
                            errorCode = error.errorCode
                        )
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
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                        if (failingUrl == null || failingUrl == appUrl || failingUrl.startsWith(appUrl)) {
                            showErrorOverlay(
                                description = description ?: "Network error",
                                errorCode = errorCode
                            )
                        }
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    val msg = consoleMessage ?: return super.onConsoleMessage(consoleMessage)
                    val text = msg.message() ?: ""
                    Log.e(
                        "ScreamRadarWebView",
                        "[${msg.messageLevel()}] $text (${msg.sourceId()}:${msg.lineNumber()})"
                    )
                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR && text.isNotBlank()) {
                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity,
                                text.take(120),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    return super.onConsoleMessage(consoleMessage)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    runOnUiThread {
                        val hasAudioPerm = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        val audioResources = req.resources.filter { res ->
                            res == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                        }.toTypedArray()

                        if (audioResources.isEmpty()) {
                            req.deny()
                            return@runOnUiThread
                        }

                        if (hasAudioPerm) {
                            req.grant(audioResources)
                        } else {
                            pendingPermissionRequest?.deny()
                            pendingPermissionRequest = req
                            requestRequiredPermissionsIfNeeded()
                        }
                    }
                }
            }

            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            loadUrl(appUrl)
        }

        contentColumn.addView(controlBar)
        contentColumn.addView(webView)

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
                webView.loadUrl(appUrl)
                retryButton.postDelayed({ retryButton.isEnabled = true }, 1200)
            }
        }

        val openBrowserButton = Button(this).apply {
            text = "فتح في المتصفح"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isAllCaps = false
            setPadding(dp(24), dp(10), dp(24), dp(10))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
            layoutParams = params
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#27272A"))
            }
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(appUrl)))
            }
        }

        errorOverlay.addView(titleText)
        errorOverlay.addView(subtitleText)
        errorOverlay.addView(errorDetailsText)
        errorOverlay.addView(retryButton)
        errorOverlay.addView(openBrowserButton)

        rootLayout.addView(contentColumn)
        rootLayout.addView(errorOverlay)
        setContentView(rootLayout)
        updateOverlayButtonState()
    }

    private fun applyLanguage(lang: String) {
        val normalized = if (lang.equals("EN", ignoreCase = true)) "EN" else "AR"
        currentLang = normalized
        AudioCaptureService.saveLanguage(this, normalized)
        if (::langToggleButton.isInitialized) {
            langToggleButton.text = normalized
        }

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_SET_LANG
            putExtra(OverlayService.EXTRA_LANG, normalized)
        }
        try {
            startService(intent)
        } catch (_: Exception) {
        }

        Toast.makeText(
            this,
            if (normalized == "EN") "Language set to English" else "تم ضبط اللغة على العربية",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun startRadarService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestRequiredPermissionsIfNeeded()
            Toast.makeText(this, "يرجى السماح بصلاحية الميكروفون أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            requestOverlayPermissionIfNeeded()
            Toast.makeText(this, "يرجى تفعيل إذن الظهور فوق التطبيقات", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, AudioCaptureService::class.java).apply {
            putExtra(OverlayService.EXTRA_LANG, currentLang)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        isRadarRunning = true
        radarToggleButton.text = "إيقاف الرادار"
        Toast.makeText(this, "تم تشغيل خدمة التقاط الصوت", Toast.LENGTH_SHORT).show()
    }

    private fun stopRadarService() {
        val intent = Intent(this, AudioCaptureService::class.java).apply {
            action = AudioCaptureService.ACTION_STOP
        }
        startService(intent)
        isRadarRunning = false
        radarToggleButton.text = "تشغيل الرادار"
        Toast.makeText(this, "تم إيقاف خدمة التقاط الصوت", Toast.LENGTH_SHORT).show()
    }

    private fun requestOverlayPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } else {
            Toast.makeText(this, "إذن الظهور العائم مفعّل", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateOverlayButtonState() {
        if (!::overlayPermButton.isInitialized) return
        val enabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        overlayPermButton.text = if (enabled) "الظهور مفعّل" else "إذن الظهور"
    }

    private fun showErrorOverlay(description: String, errorCode: Int) {
        isShowingErrorPage = true
        errorDetailsText.text = "$description ($errorCode)"
        errorOverlay.visibility = View.VISIBLE
        errorOverlay.bringToFront()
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
            val audioIndex = permissions.indexOf(Manifest.permission.RECORD_AUDIO)
            val granted = audioIndex >= 0 &&
                grantResults.size > audioIndex &&
                grantResults[audioIndex] == PackageManager.PERMISSION_GRANTED

            pendingPermissionRequest?.let { req ->
                if (granted) {
                    val audioResources = req.resources.filter {
                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    }.toTypedArray()
                    if (audioResources.isNotEmpty()) {
                        req.grant(audioResources)
                    } else {
                        req.deny()
                    }
                } else {
                    req.deny()
                }
            }
            pendingPermissionRequest = null

            if (granted && ::webView.isInitialized && !isShowingErrorPage) {
                errorOverlay.visibility = View.GONE
            }
        }
    }

    private fun requestRequiredPermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 101)
        }
    }

    override fun onPause() {
        super.onPause()
        if (::webView.isInitialized) {
            webView.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        updateOverlayButtonState()
        if (::webView.isInitialized) {
            webView.onResume()
        }
    }

    override fun onDestroy() {
        pendingPermissionRequest?.deny()
        pendingPermissionRequest = null
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun retryLoad() {
            runOnUiThread {
                isShowingErrorPage = false
                errorOverlay.visibility = View.GONE
                webView.stopLoading()
                webView.loadUrl(appUrl)
            }
        }

        @JavascriptInterface
        fun setLanguage(lang: String) {
            runOnUiThread {
                applyLanguage(lang)
            }
        }

        @JavascriptInterface
        fun requestOverlayPermission() {
            runOnUiThread {
                requestOverlayPermissionIfNeeded()
            }
        }

        @JavascriptInterface
        fun showOverlayComment(message: String, lang: String) {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    !Settings.canDrawOverlays(this@MainActivity)
                ) {
                    requestOverlayPermissionIfNeeded()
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

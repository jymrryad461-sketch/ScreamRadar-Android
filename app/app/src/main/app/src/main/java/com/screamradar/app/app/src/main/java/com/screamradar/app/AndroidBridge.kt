package com.screamradar.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.widget.Toast

class AndroidBridge(private val context: Context) {

    @JavascriptInterface
    fun showRoastOverlay(message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            Toast.makeText(context, "فعّل صلاحية الظهور فوق التطبيقات أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(context, OverlayRoastService::class.java).apply {
            putExtra(OverlayRoastService.EXTRA_MESSAGE, message)
        }
        context.startService(intent)
    }

    @JavascriptInterface
    fun hideRoastOverlay() {
        val intent = Intent(context, OverlayRoastService::class.java)
        context.stopService(intent)
    }
}

package com.shekharhandigol.firevolume

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        Log.i(TAG, "Received $action; ensuring AccessibilityService is enabled")
        val appContext = context.applicationContext
        VolumeController.init(appContext)
        VolumeController.ensureAccessibilityServiceEnabled(appContext)

        // Fire OS sometimes resets Accessibility settings a few seconds after BOOT_COMPLETED.
        val pendingResult = goAsync()
        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed({
            runCatching {
                VolumeController.ensureAccessibilityServiceEnabled(appContext)
                VolumeController.refreshDiagnostics()
            }
            pendingResult.finish()
        }, 4500L)
    }

    companion object {
        private const val TAG = "FireVolumeBoot"
    }
}

package com.shekharhandigol.firevolume

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class VolumeAccessibilityService : AccessibilityService() {

    private var hudOverlay: VolumeHudOverlay? = null
    private var logWatcher: FireOsVolumeLogWatcher? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "onServiceConnected")
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
        VolumeController.init(applicationContext)
        VolumeController.setServiceConnected(true)
        hudOverlay = VolumeHudOverlay(this)
        logWatcher = FireOsVolumeLogWatcher(applicationContext) { keyCode, target ->
            val updatedState = VolumeController.handleRemoteVolumeAction(
                keyCode = keyCode,
                target = target,
                sourceLabel = "FireOS Volume Key",
                allowDedup = true
            ) ?: return@FireOsVolumeLogWatcher
            if (updatedState.settings.showHud) {
                hudOverlay?.show(updatedState)
            }
        }.also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Key interception is handled in onKeyEvent + FireOsVolumeLogWatcher.
    }

    override fun onInterrupt() {
        Log.w(TAG, "onInterrupt")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        Log.i(TAG, "onKeyEvent action=${event.action} keyCode=${event.keyCode} (${KeyEvent.keyCodeToString(event.keyCode)}) repeat=${event.repeatCount}")
        val currentState = VolumeController.state.value

        if (currentState.learningTarget != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val captured = VolumeController.captureLearnedKey(event.keyCode)
                VolumeController.recordObservedKey(
                    event = event,
                    sourceLabel = "AccessibilityService",
                    handledAs = if (captured) "Learned custom key" else "Cancelled learning"
                )
                return event.keyCode != KeyEvent.KEYCODE_HOME
            }
            return event.keyCode != KeyEvent.KEYCODE_BACK && event.keyCode != KeyEvent.KEYCODE_HOME
        }

        if (!VolumeController.isActiveForKeyInterception()) {
            return super.onKeyEvent(event)
        }

        val target = VolumeController.resolveTargetForKeyCode(event.keyCode)
        if (target == null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                VolumeController.recordObservedKey(
                    event = event,
                    sourceLabel = "AccessibilityService",
                    handledAs = null
                )
            }
            return super.onKeyEvent(event)
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (target == KeyActionTarget.MUTE && event.repeatCount > 0) {
                return true
            }
            val updatedState = VolumeController.handleRemoteVolumeAction(
                keyCode = event.keyCode,
                target = target,
                sourceLabel = "AccessibilityService",
                allowDedup = event.repeatCount == 0
            ) ?: return true
            if (updatedState.settings.showHud) {
                hudOverlay?.show(updatedState)
            }
        }

        return true
    }

    override fun onDestroy() {
        Log.i(TAG, "onDestroy")
        logWatcher?.stop()
        logWatcher = null
        hudOverlay?.destroy()
        hudOverlay = null
        VolumeController.setServiceConnected(false)
        VolumeController.releaseDsp()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FireVolumeA11y"
    }
}

package com.shekharhandigol.firevolume

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

class FireOsVolumeLogWatcher(
    private val context: Context,
    private val onKeyIntercepted: (keyCode: Int, target: KeyActionTarget) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchJob: Job? = null
    private var repeatJob: Job? = null
    @Volatile
    private var activeProcess: Process? = null

    fun start() {
        if (watchJob?.isActive == true) return
        watchJob = scope.launch {
            while (isActive) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_LOGS
                ) == PackageManager.PERMISSION_GRANTED

                if (!granted) {
                    delay(2000)
                    continue
                }

                runCatching {
                    readLogcatLoop()
                }.onFailure { err ->
                    Log.w(TAG, "Logcat watcher error, retrying", err)
                }
                delay(1000)
            }
        }
    }

    fun stop() {
        repeatJob?.cancel()
        repeatJob = null
        watchJob?.cancel()
        watchJob = null
        runCatching { activeProcess?.destroy() }
        activeProcess = null
        scope.cancel()
    }

    private fun readLogcatLoop() {
        val startEpochSec = System.currentTimeMillis() / 1000.0
        val process = ProcessBuilder(
            "logcat",
            "-b", "main",
            "-T", "1",
            "-v", "epoch",
            "-s", "com_amazon_devicecont..:I"
        )
            .redirectErrorStream(true)
            .start()
        activeProcess = process

        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
            while (scope.isActive) {
                val line = reader.readLine() ?: break
                val match = KEY_LINE_REGEX.find(line) ?: continue
                val lineEpochSec = match.groupValues[1].toDoubleOrNull() ?: continue
                if (lineEpochSec < startEpochSec - 0.5) continue

                val keyCode = match.groupValues[3].toIntOrNull() ?: continue
                val action = match.groupValues[4].toIntOrNull() ?: continue
                handleFireOsKey(keyCode, action)
            }
        }
        runCatching { process.destroy() }
        if (activeProcess === process) {
            activeProcess = null
        }
    }

    private fun handleFireOsKey(keyCode: Int, action: Int) {
        val state = VolumeController.state.value
        if (!state.settings.interceptVolumeKeys || !VolumeController.isActiveForKeyInterception()) {
            repeatJob?.cancel()
            repeatJob = null
            return
        }

        val target = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> KeyActionTarget.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> KeyActionTarget.VOLUME_DOWN
            KeyEvent.KEYCODE_VOLUME_MUTE -> KeyActionTarget.MUTE
            else -> return
        }

        if (action == KeyEvent.ACTION_DOWN) {
            repeatJob?.cancel()
            onKeyIntercepted(keyCode, target)
            if (target == KeyActionTarget.VOLUME_UP || target == KeyActionTarget.VOLUME_DOWN) {
                repeatJob = scope.launch {
                    delay(380)
                    var steps = 0
                    while (isActive && steps < 30) {
                        onKeyIntercepted(keyCode, target)
                        steps++
                        delay(110)
                    }
                }
            }
        } else if (action == KeyEvent.ACTION_UP) {
            repeatJob?.cancel()
            repeatJob = null
        }
    }

    companion object {
        private const val TAG = "FireOsVolWatcher"
        private val KEY_LINE_REGEX = Regex(
            """^\s*(\d+\.\d+)\s+.*Received Key name:\s*(\S+),\s*code:\s*(\d+),\s*action:\s*(\d+)"""
        )
    }
}

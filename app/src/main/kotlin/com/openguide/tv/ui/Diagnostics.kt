package com.openguide.tv.ui

import android.os.Build
import android.os.Process
import com.openguide.tv.BuildConfig

/**
 * What's needed to look into channels that won't play on one device: the device, where the player's
 * threads are right now (a stuck one shows exactly what it's waiting on), and the app's recent log.
 */
fun diagnosticLog(): String = buildString {
    appendLine("OpenGuide ${BuildConfig.VERSION_NAME} on ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}, ${Build.DISPLAY}")
    appendLine()
    appendLine("---- Player threads ----")
    for ((thread, stack) in Thread.getAllStackTraces()) {
        val name = thread.name
        if (!name.contains("ExoPlayer") && !name.contains("Loader") && !name.contains("main") && !name.contains("MediaCodec")) continue
        appendLine("\"$name\" ${thread.state}")
        stack.take(40).forEach { appendLine("    at $it") }
    }
    appendLine()
    appendLine("---- Log ----")
    try {
        val args = mutableListOf("logcat", "-d", "-v", "time", "-t", "4000")
        if (Build.VERSION.SDK_INT >= 24) args += listOf("--pid", Process.myPid().toString())
        val proc = ProcessBuilder(args).redirectErrorStream(true).start()
        append(proc.inputStream.bufferedReader().readText())
        proc.waitFor()
    } catch (e: Exception) {
        appendLine("Couldn't read the log: $e")
    }
}

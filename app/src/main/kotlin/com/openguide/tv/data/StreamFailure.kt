package com.openguide.tv.data

import androidx.media3.common.PlaybackException

/**
 * A short, plain reason a stream wouldn't play, shown on the TV so a problem on one device can be told
 * apart from a dead stream without a computer attached. The code stays on the end so it can be reported.
 *
 * @param code the player's error code, or null when the stream simply never started in time.
 * @param httpStatus the status a server answered with, when it refused.
 * @param causes the simple class names along the error's cause chain.
 */
fun streamFailureReason(code: Int?, httpStatus: Int? = null, causes: List<String> = emptyList()): String {
    if (code == null) return "timed out"
    val has = { name: String -> causes.any { it.contains(name) } }
    val reason = when {
        httpStatus != null -> "server refused (HTTP $httpStatus)"
        has("UnknownHost") -> "server not found"
        has("SSL") || has("CertPath") || has("Certificate") -> "secure connection failed"
        has("SocketTimeout") || code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "timed out"
        has("ConnectException") || code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "couldn't connect"
        code == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "plain http not allowed"
        code in 3000..3999 -> "unreadable stream"
        code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> "video decoder failed"
        code in 4000..4999 -> "this device can't play it"
        code in 5000..5999 -> "sound output failed"
        code in 6000..6999 -> "protected stream"
        else -> "error"
    }
    return "$reason [$code]"
}

/**
 * How far a stream got before it timed out, which tells a network that never delivers apart from a
 * device that has the stream but can't start playing it.
 *
 * @param gotPlaylist whether the stream's playlist arrived.
 * @param bufferedMs how much of the stream had downloaded.
 * @param video the video format chosen, like "avc1.64001f 1280x720", if one was.
 * @param frames how many video frames were shown.
 * @param audio the audio format chosen, if one was.
 */
fun timedOutDetail(gotPlaylist: Boolean, bufferedMs: Long, video: String?, frames: Int, audio: String?): String {
    if (!gotPlaylist) return "timed out, no answer"
    val parts = mutableListOf("got list", "${bufferedMs / 1000}s loaded")
    video?.let { parts += "$it, $frames shown" }
    audio?.let { parts += it }
    if (video == null && audio == null) parts += "no tracks"
    return "timed out (${parts.joinToString(", ")})"
}

/** How many video tracks the stream offered and how many this device says it can play. */
fun videoTracksDetail(found: Int, playable: Int): String =
    if (found == 0) "no video tracks yet" else "video $playable of $found playable"

/**
 * The result of fetching one piece of the stream directly, outside the player, which shows whether
 * the device can download the video at all and how fast.
 */
fun pieceDetail(httpStatus: Int?, bytes: Long, ms: Long, error: String? = null): String = when {
    error != null -> "piece failed: $error"
    httpStatus != 200 && httpStatus != 206 -> "piece HTTP $httpStatus"
    else -> "piece ${"%.1f".format(java.util.Locale.US, bytes / 1_000_000.0)} MB in ${"%.1f".format(java.util.Locale.US, ms / 1000.0)}s"
}

/** One line for the TV: each different reason once, in the order they happened. */
fun failureSummary(reasons: List<String>): String =
    reasons.distinct().joinToString("; ")

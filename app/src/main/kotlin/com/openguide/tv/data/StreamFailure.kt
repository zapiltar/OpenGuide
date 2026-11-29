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

/** One line for the TV: each different reason once, in the order they happened. */
fun failureSummary(reasons: List<String>): String =
    reasons.distinct().joinToString("; ")

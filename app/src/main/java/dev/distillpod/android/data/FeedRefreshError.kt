package dev.distillpod.android.data

import dev.distillpod.android.diagnostics.Diagnostics
import java.io.IOException
import org.xml.sax.SAXException

/** A feed server answered with a non-success status. */
class FeedHttpException(val code: Int, val retryAfter: Boolean = false) : IllegalStateException("Feed refresh failed (HTTP $code)")

internal class FeedOfflineException : IOException()

/** Only retry temporary failures. Leave a publisher's requested delay to a later scheduled check. */
internal fun retryableFeedError(error: Exception): Boolean = when (error) {
    is FeedHttpException -> !error.retryAfter && error.code in listOf(500, 502, 503, 504)
    is java.net.SocketException, is java.net.UnknownHostException, is java.net.SocketTimeoutException,
    is java.io.EOFException -> true
    else -> false
}

/**
 * A short reason for a failed feed refresh, shown on the affected show page (#146).
 * Raw exception text can include URLs or provider details, so only known failure kinds are described.
 */
fun feedRefreshError(error: Throwable): String = when (error) {
    is FeedHttpException -> when (error.code) {
        404, 410 -> "The feed address no longer works (HTTP ${error.code})."
        401, 403 -> "The feed refused access (HTTP ${error.code})."
        in 500..599 -> "The feed server had a problem (HTTP ${error.code}). Try again later."
        else -> "The feed server answered HTTP ${error.code}."
    }
    is SAXException -> "The feed couldn't be read. It may not be a valid podcast feed."
    is IOException -> "Couldn't reach the feed. Check your connection and try again."
    else -> FEED_REFRESH_FAILED
}

/**
 * The diagnostic reason for a refresh failure the show page explains (#294): the feed server's
 * status, an unreadable feed or no connection. These describe the publisher or the network, not an app
 * failure. Null for anything else, which remains a reported worker failure.
 */
fun feedRefreshDiagnosticReason(error: Throwable): String? = when (error) {
    is FeedHttpException -> "publisher"
    is SAXException -> "invalid_data"
    is IOException -> Diagnostics.reason(error)
    else -> null
}

private const val FEED_REFRESH_FAILED = "The feed couldn't be refreshed."
/** Stored by earlier versions; keep the current short wording. */
private const val LEGACY_FEED_REFRESH_FAILED = "Refresh failed. Saved episodes are still available."

/** The stored reason as shown to the user. */
fun feedErrorText(stored: String): String = if (stored == LEGACY_FEED_REFRESH_FAILED) FEED_REFRESH_FAILED else stored

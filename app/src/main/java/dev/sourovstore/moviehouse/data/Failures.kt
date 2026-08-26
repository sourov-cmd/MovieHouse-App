package dev.sourovstore.moviehouse.data

import android.util.Log
import kotlin.coroutines.cancellation.CancellationException

/** One tag for everything the app reports, so `adb logcat -s MovieHouse` is the whole story. */
const val LOG_TAG = "MovieHouse"

/**
 * `runCatching`, without the two things that make `runCatching` wrong here.
 *
 * It catches [CancellationException] along with everything else, so a screen that is left
 * while it is still loading reports itself as having failed, and the coroutine carries on
 * running the lines after the call inside a job that is already cancelled. Leaving a title
 * mid-resolve used to set "Could not reach MovieHouse" on a player nobody was watching and
 * then go on to ask for the deep pass anyway. Cancellation is not a failure, so it is
 * rethrown.
 *
 * It also throws the exception away. Every failure here says what it was, under one tag,
 * which is the difference between a rail that is empty and a rail that is empty because
 * the gateway answered 503.
 */
inline fun <T> catching(what: String, block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.w(LOG_TAG, what + " failed: " + describe(e), e)
        Result.failure(e)
    }

/** Short, readable and safe to show: the message when there is one, the type when there is not. */
fun describe(e: Throwable): String {
    val m = e.message?.trim()
    return if (m.isNullOrEmpty()) e.javaClass.simpleName else e.javaClass.simpleName + ": " + m
}

/**
 * What a viewer is told when something did not load. Never a stack trace, never a class
 * name: the two things they can act on are "the network" and "us".
 */
fun readable(e: Throwable): String = when (e) {
    is java.net.UnknownHostException, is java.net.ConnectException ->
        "No connection to MovieHouse"
    is java.net.SocketTimeoutException, is java.io.InterruptedIOException ->
        "MovieHouse took too long to answer"
    else -> "Could not reach MovieHouse"
}

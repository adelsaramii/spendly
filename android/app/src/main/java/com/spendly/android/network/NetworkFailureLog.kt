package com.spendly.android.network

import android.util.Log
import kotlinx.serialization.SerializationException

private const val TAG = "SpendlyNetwork"

/**
 * Logs a throwable that a network call site caught and mapped to a generic
 * user-facing result, so the real cause (connect failure, response decoding
 * failure, ...) is visible in logcat instead of being silently swallowed.
 *
 * Never logs request or response bodies or tokens:
 *  - callers pass only a fixed [operation] label;
 *  - kotlinx.serialization decoding errors can quote a slice of the JSON
 *    input in their message, so for those only the exception type and the
 *    part of the message before the quoted input are logged.
 */
internal fun logNetworkFailure(operation: String, throwable: Throwable) {
    try {
        if (throwable is SerializationException) {
            Log.w(TAG, "$operation failed: ${describeWithoutInput(throwable)}")
        } else {
            Log.w(TAG, "$operation failed", throwable)
        }
    } catch (@Suppress("TooGenericExceptionCaught") ignored: Throwable) {
        // android.util.Log is not usable on the plain JVM (unit tests): the
        // stub throws RuntimeException, the layoutlib copy on the Paparazzi
        // classpath throws UnsatisfiedLinkError. Logging must never change
        // the caller's result.
    }
}

/** Exception chain as "Type: message", with any quoted JSON input removed. */
internal fun describeWithoutInput(throwable: Throwable): String =
    generateSequence(throwable) { it.cause }
        .take(MAX_CAUSE_DEPTH)
        .joinToString(separator = " <- ") { link ->
            val safeMessage = link.message.orEmpty()
                .substringBefore("JSON input")
                .trim()
            "${link.javaClass.name}: $safeMessage"
        }

private const val MAX_CAUSE_DEPTH = 4

package com.spendly.android.network

import android.util.Log
import com.spendly.android.network.generated.model.AuthResponse
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * [logNetworkFailure] must make the swallowed cause visible in logcat
 * without ever writing response content (which may carry tokens).
 */
class NetworkFailureLogTest {

    private val message = slot<String>()

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), capture(message)) } returns 0
        every { Log.w(any<String>(), any<String>(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `decoding failure is logged with its type but without the JSON input`() {
        // A real decoding error from the app's Json: kotlinx quotes the
        // offending input in the exception message.
        val body = """{"access_token":"fake-secret-access","refresh_token":"fake-secret-refresh",""" +
            """"expires_in":"oops","user":{"id":"x","email":"qa@example.com"}}"""
        val failure = try {
            NetworkModule.provideJson().decodeFromString<AuthResponse>(body)
            fail("fixture must not decode")
            return
        } catch (e: SerializationException) {
            e
        }
        assertTrue(
            "fixture must exercise the quoted-input case",
            failure.message.orEmpty().contains("fake-secret"),
        )

        logNetworkFailure("auth/register", failure)

        verify(exactly = 1) { Log.w("SpendlyNetwork", any<String>()) }
        verify(exactly = 0) { Log.w(any<String>(), any<String>(), any()) }
        assertTrue(message.captured.startsWith("auth/register failed: "))
        assertTrue(message.captured.contains("Exception"))
        assertFalse(message.captured.contains("fake-secret"))
        assertFalse(message.captured.contains("qa@example.com"))
    }

    @Test
    fun `transport failure is logged with its stack trace`() {
        val failure = IOException("Failed to connect")

        logNetworkFailure("auth/login", failure)

        verify(exactly = 1) { Log.w("SpendlyNetwork", "auth/login failed", failure) }
    }

    @Test
    fun `logging never throws when android Log is unavailable`() {
        every { Log.w(any<String>(), any<String>(), any()) } throws UnsatisfiedLinkError("no native Log")

        logNetworkFailure("auth/login", IOException("Failed to connect"))
    }
}

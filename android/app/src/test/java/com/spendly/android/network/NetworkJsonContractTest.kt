package com.spendly.android.network

import com.spendly.android.network.generated.model.AuthResponse
import com.spendly.android.network.generated.model.Category
import com.spendly.android.network.generated.model.ErrorResponse
import com.spendly.android.network.generated.model.Expense
import com.spendly.android.network.generated.model.ExpenseCreate
import com.spendly.android.network.generated.model.ExpenseUpdate
import com.spendly.android.network.generated.model.RefreshResponse
import com.spendly.android.network.generated.model.Settings
import com.spendly.android.network.generated.model.SettingsUpdate
import com.spendly.android.network.generated.model.User
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Contract tests for the shared [kotlinx.serialization.json.Json] the app
 * hands to Retrofit. Every test goes through [NetworkModule.provideJson] -
 * never a hand-built copy - so a generated DTO that needs a serializer the
 * module does not register fails here instead of on a device.
 *
 * Fixtures mirror the JSON the backend controllers emit (snake_case keys,
 * UUIDs as canonical 36-char strings, extra server-only fields included).
 * Token values are obviously fake placeholders.
 */
class NetworkJsonContractTest {

    private val json = NetworkModule.provideJson()

    // ----- auth ------------------------------------------------------------

    @Test
    fun `auth - register 201 and login 200 body decodes into AuthResponse`() {
        val body = """
            {"user":{"id":"6635dc12-984f-4095-a07a-ca3513c38b32","email":"qa@example.com"},
             "access_token":"fake-access-token","refresh_token":"fake-refresh-token","expires_in":900}
        """.trimIndent()

        val decoded = json.decodeFromString<AuthResponse>(body)

        assertEquals(UUID.fromString("6635dc12-984f-4095-a07a-ca3513c38b32"), decoded.user.id)
        assertEquals("qa@example.com", decoded.user.email)
        assertEquals("fake-access-token", decoded.accessToken)
        assertEquals("fake-refresh-token", decoded.refreshToken)
        assertEquals(900L, decoded.expiresIn)
    }

    @Test
    fun `auth - refresh 200 body decodes into RefreshResponse`() {
        val body =
            """{"access_token":"fake-access-token","refresh_token":"fake-refresh-token","expires_in":900}"""

        val decoded = json.decodeFromString<RefreshResponse>(body)

        assertEquals("fake-access-token", decoded.accessToken)
        assertEquals("fake-refresh-token", decoded.refreshToken)
        assertEquals(900L, decoded.expiresIn)
    }

    @Test
    fun `auth - error body decodes into ErrorResponse`() {
        val body = """
            {"error":"email_already_registered","message":"email already registered",
             "timestamp":"2026-11-30T10:15:30.123456+01:00"}
        """.trimIndent()

        val decoded = json.decodeFromString<ErrorResponse>(body)

        assertEquals("email_already_registered", decoded.error)
        assertEquals("2026-11-30T10:15:30.123456+01:00", decoded.timestamp)
    }

    @Test
    fun `auth - User round-trips its UUID id as a plain string`() {
        val user = User(
            id = UUID.fromString("6635dc12-984f-4095-a07a-ca3513c38b32"),
            email = "qa@example.com",
        )

        val encoded = json.encodeToString(user)

        assertEquals(
            """{"id":"6635dc12-984f-4095-a07a-ca3513c38b32","email":"qa@example.com"}""",
            encoded,
        )
        assertEquals(user, json.decodeFromString<User>(encoded))
    }

    @Test
    fun `auth - malformed UUID is rejected as a SerializationException`() {
        val body = """{"id":"not-a-uuid","email":"qa@example.com"}"""

        assertThrows(SerializationException::class.java) {
            json.decodeFromString<User>(body)
        }
    }

    // ----- categories ------------------------------------------------------

    @Test
    fun `categories - list body decodes into Category list ignoring server-only fields`() {
        val body = """
            [{"id":"0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01","name":"Groceries",
              "color_token":"hue-1","created_at":"2026-11-30T09:00:00.123456Z"},
             {"id":"0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a02","name":"Transport",
              "color_token":"hue-2","created_at":"2026-11-30T09:00:01Z"}]
        """.trimIndent()

        val decoded = json.decodeFromString<List<Category>>(body)

        assertEquals(2, decoded.size)
        assertEquals(UUID.fromString("0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01"), decoded[0].id)
        assertEquals("Groceries", decoded[0].name)
        assertEquals("Transport", decoded[1].name)
    }

    // ----- expenses --------------------------------------------------------

    @Test
    fun `expenses - contract-shaped body decodes into Expense with UUID id and category`() {
        val body = """
            {"id":"7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e10","amount":"12.50","currency_code":"USD",
             "description":"Lunch","category_id":"0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01",
             "occurred_on":"2026-11-30","created_at":"2026-11-30T09:00:00.123456Z"}
        """.trimIndent()

        val decoded = json.decodeFromString<Expense>(body)

        assertEquals(UUID.fromString("7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e10"), decoded.id)
        assertEquals(UUID.fromString("0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01"), decoded.categoryId)
        assertEquals("12.50", decoded.amount)
        assertEquals("2026-11-30", decoded.occurredOn)
    }

    @Test
    fun `expenses - explicit null and absent category_id both decode to null`() {
        val withNull = """
            {"id":"7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e10","amount":"3.00","occurred_on":"2026-11-30",
             "description":null,"category_id":null}
        """.trimIndent()
        val absent =
            """{"id":"7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e10","amount":"3.00","occurred_on":"2026-11-30"}"""

        assertNull(json.decodeFromString<Expense>(withNull).categoryId)
        assertNull(json.decodeFromString<Expense>(absent).categoryId)
    }

    @Test
    fun `expenses - list body decodes into Expense list`() {
        val body = """
            [{"id":"7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e10","amount":"12.50","occurred_on":"2026-11-30",
              "category_id":"0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01"},
             {"id":"7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e11","amount":"4.00","occurred_on":"2026-11-29",
              "category_id":null}]
        """.trimIndent()

        val decoded = json.decodeFromString<List<Expense>>(body)

        assertEquals(2, decoded.size)
        assertEquals(UUID.fromString("7f3c2f4e-52c1-4b5a-8f0e-5b8a2d1c9e11"), decoded[1].id)
    }

    @Test
    fun `expenses - ExpenseCreate encodes its UUID category_id as a plain string`() {
        val request = ExpenseCreate(
            amount = "12.50",
            occurredOn = "2026-11-30",
            currencyCode = "USD",
            description = "Lunch",
            categoryId = UUID.fromString("0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01"),
        )

        val encoded = json.encodeToString(request)

        assertEquals(
            """{"amount":"12.50","occurred_on":"2026-11-30","currency_code":"USD",""" +
                """"description":"Lunch","category_id":"0b0e3f0a-3a53-4d0f-9d55-0a2c0c6f7a01"}""",
            encoded,
        )
    }

    @Test
    fun `expenses - ExpenseUpdate omits a null category_id`() {
        val request = ExpenseUpdate(amount = "3.00", occurredOn = "2026-11-30")

        val encoded = json.encodeToString(request)

        assertEquals("""{"amount":"3.00","occurred_on":"2026-11-30"}""", encoded)
        assertFalse(encoded.contains("category_id"))
    }

    // ----- settings --------------------------------------------------------

    @Test
    fun `settings - get body decodes into Settings`() {
        val body = """{"currency_code":"EUR","locale":"en-US","dark_mode":false}"""

        val decoded = json.decodeFromString<Settings>(body)

        assertEquals(Settings(currencyCode = "EUR", locale = "en-US", darkMode = false), decoded)
    }

    @Test
    fun `settings - SettingsUpdate encodes snake_case keys`() {
        val request = SettingsUpdate(currencyCode = "EUR", locale = "en-US", darkMode = true)

        val encoded = json.encodeToString(request)

        assertEquals("""{"currency_code":"EUR","locale":"en-US","dark_mode":true}""", encoded)
    }
}

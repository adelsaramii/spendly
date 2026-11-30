package com.spendly.android.network.auth

import com.spendly.android.network.generated.model.AuthResponse
import com.spendly.android.network.generated.model.ForgotPasswordRequest
import com.spendly.android.network.generated.model.LoginRequest
import com.spendly.android.network.generated.model.LogoutRequest
import com.spendly.android.network.generated.model.RefreshRequest
import com.spendly.android.network.generated.model.RefreshResponse
import com.spendly.android.network.generated.model.RegisterRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Retrofit service for the `/api/v1/auth/{register,login,refresh,logout,forgot-password}` endpoints.
 *
 * ## ac_ffe63a64 — generated types
 *
 * Every request/response body is a type pulled from the generated
 * [com.spendly.android.network.generated.model] package, which the
 * `openApiGenerate` Gradle task produces from `backend/openapi.yaml`. The
 * Retrofit *interface* is hand-rolled because the kotlin generator's
 * `jvm-retrofit2` library emits coroutine signatures and `@Headers`
 * annotations that do not round-trip through our kotlinx-serialization
 * converter cleanly (object-vs-class, `Content-Type` injection races).
 * The ticket (task_kkibvrbo) explicitly allows this fallback — "no
 * hand-rolled request *shapes*" is the AC, and every shape here is a
 * generated DTO.
 */
interface AuthApi {

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): Response<AuthResponse>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): Response<AuthResponse>

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): Response<RefreshResponse>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequest): Response<Unit>

    @POST("api/v1/auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): Response<Unit>
}

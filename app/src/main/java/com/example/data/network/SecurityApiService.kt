package com.example.data.network

import com.example.data.model.BrowserAuthVerifyRequest
import com.example.data.model.BrowserAuthVerifyResponse
import com.example.data.model.DeviceActivateRequest
import com.example.data.model.DeviceActivateResponse
import com.example.data.model.DeviceAuthenticateRequest
import com.example.data.model.DeviceAuthenticateResponse
import com.example.data.model.PendingBrowserChallengeResponse
import com.example.data.model.DeviceRegisterRequest
import com.example.data.model.DeviceRegisterResponse
import com.example.data.model.DeviceRenewRequest
import com.example.data.model.DeviceRevocationResponse
import com.example.data.model.DeviceStatusResponse
import com.example.data.model.DeviceUnregisterRequest
import com.example.data.model.GenericStatusResponse
import com.example.data.model.SecurityKeyIssueRequest
import com.example.data.model.SecurityKeyRenewRequest
import com.example.data.model.SecurityKeyResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface SecurityApiService {

  @POST("devices/register")
  suspend fun registerDevice(
    @Body request: DeviceRegisterRequest,
  ): Response<DeviceRegisterResponse>

  @POST("devices/activate")
  suspend fun activateDevice(
    @Body request: DeviceActivateRequest,
  ): Response<DeviceActivateResponse>

  @GET("devices/{deviceId}/status")
  suspend fun checkDeviceStatus(
    @Path("deviceId") deviceId: String,
  ): Response<DeviceStatusResponse>

  @POST("keys/issue")
  suspend fun issueSecurityKey(
    @Body request: SecurityKeyIssueRequest,
  ): Response<SecurityKeyResponse>

  @POST("keys/renew")
  suspend fun renewSecurityKey(
    @Body request: SecurityKeyRenewRequest,
  ): Response<SecurityKeyResponse>

  @POST("devices/authenticate")
  suspend fun authenticateDevice(
    @Body request: DeviceAuthenticateRequest,
  ): Response<DeviceAuthenticateResponse>

  @GET("devices/{deviceId}/revocation")
  suspend fun checkDeviceRevocation(
    @Path("deviceId") deviceId: String,
  ): Response<DeviceRevocationResponse>

  @POST("devices/renew")
  suspend fun renewDevice(
    @Body request: DeviceRenewRequest,
  ): Response<DeviceActivateResponse>

  @POST("devices/unregister")
  suspend fun unregisterDevice(
    @Body request: DeviceUnregisterRequest,
  ): Response<GenericStatusResponse>

  @GET("browser-auth/pending/{deviceId}")
  suspend fun fetchPendingBrowserChallenge(
    @Path("deviceId") deviceId: String,
  ): Response<PendingBrowserChallengeResponse>

  @POST("browser-auth/verify")
  suspend fun verifyBrowserAuth(
    @Body request: BrowserAuthVerifyRequest,
  ): Response<BrowserAuthVerifyResponse>
}

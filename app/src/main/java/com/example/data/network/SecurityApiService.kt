package com.example.data.network

import com.example.data.model.ActivationChallengeRequest
import com.example.data.model.ActivationChallengeResponse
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
import com.example.data.model.DeviceStatusRequest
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
import retrofit2.http.Query

interface SecurityApiService {

  @POST(SecurityEndpoints.DEVICES_REGISTER)
  suspend fun registerDevice(
    @Body request: DeviceRegisterRequest,
  ): Response<DeviceRegisterResponse>

  @POST(SecurityEndpoints.DEVICES_ACTIVATE)
  suspend fun activateDevice(
    @Body request: DeviceActivateRequest,
  ): Response<DeviceActivateResponse>

  @POST(SecurityEndpoints.DEVICES_ACTIVATION_CHALLENGE)
  suspend fun requestActivationChallenge(
    @Body request: ActivationChallengeRequest,
  ): Response<ActivationChallengeResponse>

  @POST(SecurityEndpoints.DEVICES_ACTIVATE_CHALLENGE)
  suspend fun requestActivationChallengeAltPost(
    @Body request: ActivationChallengeRequest,
  ): Response<ActivationChallengeResponse>

  @POST(SecurityEndpoints.DEVICES_CHALLENGE)
  suspend fun requestDeviceChallengePost(
    @Body request: ActivationChallengeRequest,
  ): Response<ActivationChallengeResponse>

  @GET(SecurityEndpoints.DEVICES_CHALLENGE_BY_PATH)
  suspend fun requestDeviceChallengeByPath(
    @Path("deviceId") deviceId: String,
  ): Response<ActivationChallengeResponse>

  @GET(SecurityEndpoints.DEVICES_ACTIVATION_CHALLENGE_BY_PATH)
  suspend fun requestActivationChallengeByPath(
    @Path("deviceId") deviceId: String,
  ): Response<ActivationChallengeResponse>

  @GET(SecurityEndpoints.DEVICES_ACTIVATION_CHALLENGE)
  suspend fun requestActivationChallengeByQuery(
    @Query("device_id") deviceId: String,
  ): Response<ActivationChallengeResponse>

  @GET(SecurityEndpoints.DEVICES_STATUS_BY_PATH)
  suspend fun checkDeviceStatus(
    @Path("deviceId") deviceId: String,
  ): Response<DeviceStatusResponse>

  @GET(SecurityEndpoints.DEVICES_STATUS_QUERY)
  suspend fun checkDeviceStatusByQuery(
    @Query("device_id") deviceId: String,
  ): Response<DeviceStatusResponse>

  @GET(SecurityEndpoints.DEVICES_RESOURCE_BY_PATH)
  suspend fun checkDeviceStatusByResource(
    @Path("deviceId") deviceId: String,
  ): Response<DeviceStatusResponse>

  @POST(SecurityEndpoints.DEVICES_STATUS_QUERY)
  suspend fun checkDeviceStatusPost(
    @Body request: DeviceStatusRequest,
  ): Response<DeviceStatusResponse>

  @POST(SecurityEndpoints.KEYS_ISSUE)
  suspend fun issueSecurityKey(
    @Body request: SecurityKeyIssueRequest,
  ): Response<SecurityKeyResponse>

  @POST(SecurityEndpoints.KEYS_RENEW)
  suspend fun renewSecurityKey(
    @Body request: SecurityKeyRenewRequest,
  ): Response<SecurityKeyResponse>

  @POST(SecurityEndpoints.DEVICES_AUTHENTICATE)
  suspend fun authenticateDevice(
    @Body request: DeviceAuthenticateRequest,
  ): Response<DeviceAuthenticateResponse>

  @GET(SecurityEndpoints.DEVICES_REVOCATION_BY_PATH)
  suspend fun checkDeviceRevocation(
    @Path("deviceId") deviceId: String,
  ): Response<DeviceRevocationResponse>

  @GET(SecurityEndpoints.DEVICES_REVOCATION_QUERY)
  suspend fun checkDeviceRevocationByQuery(
    @Query("device_id") deviceId: String,
  ): Response<DeviceRevocationResponse>

  @POST(SecurityEndpoints.DEVICES_REVOCATION_QUERY)
  suspend fun checkDeviceRevocationPost(
    @Body request: DeviceStatusRequest,
  ): Response<DeviceRevocationResponse>

  @POST(SecurityEndpoints.DEVICES_RENEW)
  suspend fun renewDevice(
    @Body request: DeviceRenewRequest,
  ): Response<DeviceActivateResponse>

  @POST(SecurityEndpoints.DEVICES_UNREGISTER)
  suspend fun unregisterDevice(
    @Body request: DeviceUnregisterRequest,
  ): Response<GenericStatusResponse>

  @GET(SecurityEndpoints.BROWSER_AUTH_PENDING_BY_PATH)
  suspend fun fetchPendingBrowserChallenge(
    @Path("deviceId") deviceId: String,
  ): Response<PendingBrowserChallengeResponse>

  @POST(SecurityEndpoints.BROWSER_AUTH_VERIFY)
  suspend fun verifyBrowserAuth(
    @Body request: BrowserAuthVerifyRequest,
  ): Response<BrowserAuthVerifyResponse>
}

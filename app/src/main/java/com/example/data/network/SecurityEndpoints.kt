package com.example.data.network

/**
 * Single source of truth for Website Backend origin, Admin Panel URL,
 * and REST route paths used by the Android Security application.
 */
object SecurityEndpoints {
  const val DEFAULT_HOST = "ronova.cyou"
  const val ADMIN_ORIGIN = "https://$DEFAULT_HOST"
  const val ADMIN_PANEL_URL = "$ADMIN_ORIGIN/admin"
  const val DEFAULT_API_BASE_URL = "$ADMIN_ORIGIN/api/v1/security/"

  // Primary routes under /api/v1/security/
  const val DEVICES_REGISTER = "devices/register"
  const val DEVICES_ACTIVATE = "devices/activate"
  const val DEVICES_AUTHENTICATE = "devices/authenticate"
  const val DEVICES_RENEW = "devices/renew"
  const val DEVICES_UNREGISTER = "devices/unregister"

  const val DEVICES_STATUS_BY_PATH = "devices/{deviceId}/status"
  const val DEVICES_STATUS_QUERY = "devices/status"
  const val DEVICES_RESOURCE_BY_PATH = "devices/{deviceId}"

  const val DEVICES_REVOCATION_BY_PATH = "devices/{deviceId}/revocation"
  const val DEVICES_REVOCATION_QUERY = "devices/revocation"

  const val KEYS_ISSUE = "keys/issue"
  const val KEYS_RENEW = "keys/renew"

  const val BROWSER_AUTH_PENDING_BY_PATH = "browser-auth/pending/{deviceId}"
  const val BROWSER_AUTH_VERIFY = "browser-auth/verify"
}

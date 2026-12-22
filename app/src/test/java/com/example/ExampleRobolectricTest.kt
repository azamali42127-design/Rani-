package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Rani AI", appName)
  }

  @Test
  fun `sso session store persists tokens and onboarding bypass flags`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.auth.RaniSsoSessionStore.clearSession(context)
    org.junit.Assert.assertFalse(com.example.auth.RaniSsoSessionStore.hasValidSsoSession(context))

    val session = com.example.auth.SsoSessionState(
      uid = "uid_pk_01",
      identifier = "+923001234567",
      displayName = "Azam",
      providerLabel = "Mobile",
      jwtToken = "jwt_abc_123",
      refreshToken = "refresh_xyz_789"
    )
    com.example.auth.RaniSsoSessionStore.saveVerifiedSession(context, session)
    org.junit.Assert.assertTrue(com.example.auth.RaniSsoSessionStore.hasValidSsoSession(context))

    val loaded = com.example.auth.RaniSsoSessionStore.loadSession(context)
    assertEquals("+923001234567", loaded?.identifier)
    assertEquals("jwt_abc_123", loaded?.jwtToken)
    org.junit.Assert.assertTrue(loaded?.isOnboardingComplete == true)
    org.junit.Assert.assertTrue(loaded?.skipExtraScreens == true)

    com.example.auth.RaniSsoSessionStore.clearSession(context)
    org.junit.Assert.assertFalse(com.example.auth.RaniSsoSessionStore.hasValidSsoSession(context))
  }

  @Test
  fun `fly backend client parses real token json and rejects missing token`() {
    val validJson = org.json.JSONObject(
      """
      {
        "jwtToken": "eyJhbGciOiJIUzI1NiJ9.payload.sig",
        "refreshToken": "ref_92_abc",
        "expiresInSeconds": 7200,
        "user": {
          "uid": "usr_azam_01",
          "phone": "+923001234567",
          "displayName": "Azam"
        },
        "isOnboardingComplete": true,
        "skipExtraScreens": true
      }
      """.trimIndent()
    )
    val parsed = com.example.network.RaniFlyBackendClient.parseAuthTokenResponse(
      json = validJson,
      fallbackIdentifier = "+923001234567",
      fallbackProvider = "backend_phone_otp"
    )
    assertEquals("eyJhbGciOiJIUzI1NiJ9.payload.sig", parsed?.jwtToken)
    assertEquals("ref_92_abc", parsed?.refreshToken)
    assertEquals("usr_azam_01", parsed?.uid)
    assertEquals("Azam", parsed?.displayName)
    org.junit.Assert.assertTrue(parsed?.isOnboardingComplete == true)
    org.junit.Assert.assertTrue(parsed?.skipExtraScreens == true)

    val missingTokenJson = org.json.JSONObject("""{"ok": true, "message": "no token"}""")
    val rejected = com.example.network.RaniFlyBackendClient.parseAuthTokenResponse(
      json = missingTokenJson,
      fallbackIdentifier = "+923001234567",
      fallbackProvider = "backend_phone_otp"
    )
    assertEquals(null, rejected)
  }
}


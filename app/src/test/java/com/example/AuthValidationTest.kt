package com.example

import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthValidationTest {

    @Test
    fun normalizesValidBangladeshPhoneNumbersToE164() {
        assertEquals("+8801712345678", AuthValidation.normalizePhoneNumber("01712345678").getOrNull())
        assertEquals("+8801812345678", AuthValidation.normalizePhoneNumber("1812345678").getOrNull())
        assertEquals("+8801912345678", AuthValidation.normalizePhoneNumber("+8801912345678").getOrNull())
        assertEquals("+8801612345678", AuthValidation.normalizePhoneNumber("01612-345-678").getOrNull())
        assertEquals("+8801312345678", AuthValidation.normalizePhoneNumber("8801312345678").getOrNull())
    }

    @Test
    fun rejectsInvalidPhoneNumbers() {
        assertTrue(AuthValidation.normalizePhoneNumber("").isFailure)
        assertTrue(AuthValidation.normalizePhoneNumber("01112345678").isFailure) // invalid BD operator prefix
        assertTrue(AuthValidation.normalizePhoneNumber("01712").isFailure)
        assertTrue(AuthValidation.normalizePhoneNumber("abcdefghijk").isFailure)
    }

    @Test
    fun validatesSixDigitOtpCodes() {
        assertTrue(AuthValidation.isValidOtpCode("123456"))
        assertTrue(AuthValidation.isValidOtpCode(" 009911 "))
        assertFalse(AuthValidation.isValidOtpCode("12345"))
        assertFalse(AuthValidation.isValidOtpCode("1234567"))
        assertFalse(AuthValidation.isValidOtpCode("12a456"))
    }

    @Test
    fun normalizesAndValidatesUsernamesAndDisplayNames() {
        assertEquals("@noyon_bd.1", AuthValidation.normalizeUsername("@Noyon_BD.1").getOrNull())
        assertEquals("@dhaka_reels", AuthValidation.normalizeUsername("dhaka_reels").getOrNull())
        assertTrue(AuthValidation.normalizeUsername("ab").isFailure)
        assertTrue(AuthValidation.normalizeUsername("bad user!").isFailure)
        assertTrue(AuthValidation.isValidDisplayName("Noyon Khan"))
        assertFalse(AuthValidation.isValidDisplayName("A"))
    }

    @Test
    fun mapsDisabledProviderAndNetworkErrorsHonestly() {
        val phoneDisabled = FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "This operation is not allowed.")
        val phoneMsg = AuthValidation.mapAuthError(phoneDisabled, AuthProviderKind.PHONE)
        assertTrue(phoneMsg.contains("Firebase Console"))
        assertTrue(phoneMsg.contains("Phone"))

        val fbDisabled = FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "This operation is not allowed.")
        val fbMsg = AuthValidation.mapAuthError(fbDisabled, AuthProviderKind.FACEBOOK)
        assertTrue(fbMsg.contains("Facebook"))
        assertTrue(fbMsg.contains("Meta App ID"))

        val netErr = FirebaseNetworkException("network error")
        val netMsg = AuthValidation.mapAuthError(netErr, AuthProviderKind.GOOGLE)
        assertTrue(netMsg.contains("ইন্টারনেট"))
    }
}

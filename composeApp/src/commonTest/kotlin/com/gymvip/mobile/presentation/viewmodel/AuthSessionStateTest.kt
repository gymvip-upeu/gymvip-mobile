package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.repository.AuthState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthSessionStateTest {

    @Test
    fun unauthenticatedDiscardsPreviousMfaChallenge() {
        val challenge = AuthUiState(rememberedIdentifier = "member@example.test")
            .applyAuthState(AuthState.MfaChallengeRequired("test-challenge", "member@example.test", "MFA"))
        val signedOut = challenge.applyAuthState(AuthState.Unauthenticated)

        assertFalse(signedOut.mfaRequired)
        assertNull(signedOut.mfaChallengeToken)
        assertNull(signedOut.mfaEmail)
        assertNull(signedOut.mfaMessage)
        assertEquals("member@example.test", signedOut.rememberedIdentifier)
    }

    @Test
    fun passwordChangeAndDirectoryStatesDoNotShareAccountState() {
        val directory = AuthUiState().applyAuthState(AuthState.DirectoryOnly("directory-account"))
        val password = directory.applyAuthState(
            AuthState.PasswordChangeRequired("other-account", "other@example.test")
        )
        val nextDirectory = password.applyAuthState(AuthState.DirectoryOnly("next-account"))

        assertFalse(password.directoryOnly)
        assertNull(password.preferenceAccountId)
        assertTrue(password.mustChangePassword)
        assertEquals("other@example.test", password.accessEmail)
        assertTrue(nextDirectory.directoryOnly)
        assertEquals("next-account", nextDirectory.preferenceAccountId)
        assertFalse(nextDirectory.mustChangePassword)
        assertNull(nextDirectory.accessEmail)
    }
}

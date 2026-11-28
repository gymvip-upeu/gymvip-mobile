package com.gymvip.mobile.domain

import com.gymvip.mobile.domain.model.isValidContactPhone
import com.gymvip.mobile.domain.model.isValidPersonName
import com.gymvip.mobile.domain.model.sanitizeContactPhone
import com.gymvip.mobile.domain.model.sanitizePersonName
import com.gymvip.mobile.domain.usecase.MemberPasswordPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileAndPasswordRulesTest {
    @Test
    fun profileNamesAcceptSpanishLettersAndRejectNumbers() {
        assertTrue(isValidPersonName("María José"))
        assertTrue(isValidPersonName("O'Connor-Pérez"))
        assertFalse(isValidPersonName("Jorge 2"))
        assertEquals("Jorge Pérez", sanitizePersonName("Jorge2 Pérez"))
    }

    @Test
    fun phoneAcceptsOnlyTelephoneCharactersAndUsefulDigitCount() {
        assertEquals("+51 987-654-321", sanitizeContactPhone("+51 987-654-321 ext").trim())
        assertTrue(isValidContactPhone("+51 987-654-321"))
        assertTrue(isValidContactPhone(""))
        assertFalse(isValidContactPhone("1234"))
    }

    @Test
    fun passwordPolicyMatchesBackendLengthCompositionAndUtf8Limit() {
        assertTrue(MemberPasswordPolicy.isValid("Aa1234567890"))
        assertFalse(MemberPasswordPolicy.isValid("shortA123"))
        assertFalse(MemberPasswordPolicy.isValid("aaaaaaaaaaaa1"))
        assertFalse(MemberPasswordPolicy.isValid("AAAAAAAAAAAA1"))
        assertTrue(MemberPasswordPolicy.isValid("Aa1" + "x".repeat(69)))
        assertFalse(MemberPasswordPolicy.isValid("Aa1" + "x".repeat(70)))
    }
}

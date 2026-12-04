package com.gymvip.mobile.features.gyms

import com.gymvip.mobile.features.saas.CompanyRucLookup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CompanyRucLookupStateTest {
    private val rucA = "20123456786"
    private val rucB = "20100070970"

    @Test fun partialWrongChecksumAndNonAsciiRucsNeverReachLookup() = runTest {
        val requested = mutableListOf<String>()
        val form = CompanyRucLookupState(this) { ruc -> requested += ruc; Result.success(found(ruc)) }
        for (invalid in listOf("20", "20123456789", "٢٠١٢٣٤٥٦٧٨٦")) {
            form.updateRuc(invalid)
            form.consult()
            form.consult(explicitRetry = true)
            runCurrent()
        }
        assertTrue(requested.isEmpty())
    }

    @Test fun validRucLooksUpAutomaticallyAfterDebounceAndUsesOneCall() = runTest {
        val requested = mutableListOf<String>()
        val form = CompanyRucLookupState(this) { ruc -> requested += ruc; Result.success(found(ruc)) }
        for (length in 1..rucA.length) form.updateRuc(rucA.take(length))
        advanceTimeBy(349)
        runCurrent()
        assertTrue(requested.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        form.consult()
        assertEquals(listOf(rucA), requested)
    }

    @Test fun changingRucBeforeDebounceOnlyConsultsTheLastValidValue() = runTest {
        val requested = mutableListOf<String>()
        val form = CompanyRucLookupState(this) { ruc -> requested += ruc; Result.success(found(ruc)) }
        form.updateRuc(rucA)
        advanceTimeBy(200)
        form.updateRuc(rucB)
        advanceTimeBy(350)
        runCurrent()
        assertEquals(listOf(rucB), requested)
    }

    @Test fun enterBlurAndButtonShareOneCallEvenWithDebounceScheduled() = runTest {
        val requested = mutableListOf<String>()
        val form = CompanyRucLookupState(this) { ruc -> requested += ruc; Result.success(found(ruc)) }
        form.updateRuc(rucA)
        runCurrent()
        assertTrue(requested.isEmpty())
        form.consult()
        form.consult()
        form.consult(explicitRetry = true)
        runCurrent()
        advanceTimeBy(350)
        runCurrent()
        form.consult()
        form.consult(explicitRetry = true)
        runCurrent()
        assertEquals(listOf(rucA), requested)
        assertEquals("Razón $rucA", form.businessName)
        assertEquals("Dirección $rucA", form.address)
    }

    @Test fun lateResultCannotOverwriteNewRucOrManualEdits() = runTest {
        val responses = mutableMapOf<String, Continuation<Result<CompanyRucLookup>>>()
        val form = CompanyRucLookupState(this) { ruc -> suspendCoroutine { responses[ruc] = it } }
        form.updateRuc(rucA)
        form.consult()
        runCurrent()
        form.updateRuc(rucB)
        form.consult()
        runCurrent()
        form.editBusinessName("Mi razón social")
        responses.getValue(rucB).resume(Result.success(found(rucB)))
        runCurrent()
        responses.getValue(rucA).resume(Result.success(found(rucA)))
        runCurrent()
        assertEquals("Mi razón social", form.businessName)
        assertEquals("Dirección $rucB", form.address)
        form.updateRuc(rucA)
        assertEquals("Mi razón social", form.businessName)
        assertEquals("", form.address)
        form.close()
    }

    @Test fun disposingFormRejectsLateResultAndCreatesCleanStateForAnotherAccount() = runTest {
        lateinit var response: Continuation<Result<CompanyRucLookup>>
        val old = CompanyRucLookupState(this) { suspendCoroutine { response = it } }
        old.updateRuc(rucA)
        old.consult()
        runCurrent()
        old.close()
        val replacement = CompanyRucLookupState(this) { ruc -> Result.success(found(ruc)) }
        replacement.updateRuc(rucB)
        replacement.consult()
        response.resume(Result.success(found(rucA)))
        runCurrent()
        assertEquals("", old.businessName)
        assertEquals("Razón $rucB", replacement.businessName)
    }

    @Test fun pendingAndRetryableFailurePreserveDeclaredValuesAndRequireExplicitRetry() = runTest {
        var calls = 0
        val form = CompanyRucLookupState(this) { ruc ->
            calls++
            Result.success(if (calls == 1) CompanyRucLookup(false, "PROVIDER_QUOTA_EXCEEDED", retryable = true) else found(ruc))
        }
        form.updateRuc(rucA)
        form.editBusinessName("Declarada")
        form.editAddress("Declarada por el contacto")
        form.consult()
        assertIs<CompanyRucStatus.Loading>(form.status)
        assertTrue(form.validRuc)
        assertEquals("Declarada", form.businessName)
        runCurrent()
        assertIs<CompanyRucStatus.Unavailable>(form.status)
        form.consult()
        runCurrent()
        assertEquals(1, calls)
        form.consult(explicitRetry = true)
        runCurrent()
        assertEquals(2, calls)
        assertEquals("Declarada", form.businessName)
        assertEquals("Declarada por el contacto", form.address)
    }

    @Test fun editingRucCancelsLookupWithoutConvertingCancellationIntoAnError() = runTest {
        var cancelled = false
        val form = CompanyRucLookupState(this) {
            try {
                suspendCancellableCoroutine<Result<CompanyRucLookup>> {}
            } catch (error: CancellationException) {
                cancelled = true
                throw error
            }
        }
        form.updateRuc(rucA)
        form.consult()
        runCurrent()
        form.updateRuc("20")
        runCurrent()
        assertTrue(cancelled)
        assertFalse(form.validRuc)
        assertIs<CompanyRucStatus.Idle>(form.status)
    }

    private fun found(ruc: String) = CompanyRucLookup(
        success = true,
        code = "FOUND",
        ruc = ruc,
        businessName = "Razón $ruc",
        address = "Dirección $ruc"
    )
}

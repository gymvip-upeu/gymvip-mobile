package com.gymvip.mobile.features.gyms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymvip.mobile.features.saas.CompanyRucLookup
import com.gymvip.mobile.features.saas.isValidCompanyRuc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal sealed interface CompanyRucStatus {
    data object Idle : CompanyRucStatus
    data object Loading : CompanyRucStatus
    data class Found(val lookup: CompanyRucLookup) : CompanyRucStatus
    data class Unavailable(val code: String, val retryable: Boolean) : CompanyRucStatus
}

internal class CompanyRucLookupState(
    private val scope: CoroutineScope,
    private val lookup: suspend (String) -> Result<CompanyRucLookup>
) {
    var ruc by mutableStateOf("")
        private set
    var businessName by mutableStateOf("")
        private set
    var address by mutableStateOf("")
        private set
    var status by mutableStateOf<CompanyRucStatus>(CompanyRucStatus.Idle)
        private set

    val validRuc get() = isValidCompanyRuc(ruc)
    val canConsult get() = validRuc && (status == CompanyRucStatus.Idle ||
        (status as? CompanyRucStatus.Unavailable)?.retryable == true)

    private var nameWasEdited = false
    private var addressWasEdited = false
    private var generation = 0
    private var closed = false
    private var pending: Job? = null
    private var deferredLookup: Job? = null

    fun updateRuc(input: String) {
        // Keep one extra digit so an oversized paste does not become a valid RUC by truncation.
        val digits = input.filter { it in '0'..'9' }.take(12)
        if (closed || ruc == digits) return
        invalidateLookup()
        ruc = digits
        status = CompanyRucStatus.Idle
        if (!nameWasEdited) businessName = ""
        if (!addressWasEdited) address = ""
        if (validRuc) {
            val scheduledGeneration = generation
            deferredLookup = scope.launch {
                delay(350)
                deferredLookup = null
                if (scheduledGeneration == generation) consult()
            }
        }
    }

    fun editBusinessName(value: String) {
        nameWasEdited = true
        businessName = value
    }

    fun editAddress(value: String) {
        addressWasEdited = true
        address = value
    }

    fun consult(explicitRetry: Boolean = false) {
        if (closed || !canConsult || (status != CompanyRucStatus.Idle && !explicitRetry)) return
        deferredLookup?.cancel()
        deferredLookup = null
        val requestedRuc = ruc
        val requestedGeneration = ++generation
        status = CompanyRucStatus.Loading
        pending = scope.launch {
            val result = lookup(requestedRuc).getOrElse { error ->
                if (error is CancellationException) throw error
                CompanyRucLookup(false, "PROVIDER_UNAVAILABLE", retryable = true)
            }
            if (requestedGeneration != generation) return@launch
            status = when {
                !result.success -> CompanyRucStatus.Unavailable(result.code, result.retryable)
                result.code != "FOUND" || result.ruc != requestedRuc ->
                    CompanyRucStatus.Unavailable("PROVIDER_INVALID_RESPONSE", retryable = true)
                else -> {
                    if (!nameWasEdited) businessName = result.businessName.orEmpty()
                    if (!addressWasEdited) address = result.address.orEmpty()
                    CompanyRucStatus.Found(result)
                }
            }
        }
    }

    fun close() {
        closed = true
        invalidateLookup()
    }

    private fun invalidateLookup() {
        generation++
        deferredLookup?.cancel()
        deferredLookup = null
        pending?.cancel()
        pending = null
    }
}

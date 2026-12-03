package com.gymvip.mobile.features.saas

import kotlinx.serialization.Serializable

private val rucWeights = intArrayOf(5, 4, 3, 2, 7, 6, 5, 4, 3, 2)

internal fun isValidCompanyRuc(ruc: String): Boolean {
    if (ruc.length != 11 || ruc.any { it !in '0'..'9' }) return false
    val sum = rucWeights.indices.sumOf { (ruc[it] - '0') * rucWeights[it] }
    return (11 - sum % 11) % 10 == ruc.last() - '0'
}

@Serializable
internal data class CompanyRucLookupRequest(val ruc: String) {
    override fun toString() = "CompanyRucLookupRequest(datos omitidos)"
}

@Serializable
data class CompanyRucLookup(
    val success: Boolean,
    val code: String,
    val retryable: Boolean = false,
    val message: String? = null,
    val ruc: String? = null,
    val businessName: String? = null,
    val fiscalStatus: String? = null,
    val fiscalCondition: String? = null,
    val address: String? = null,
    val checkedAt: String? = null,
    val cached: Boolean = false,
    val cacheAgeSeconds: Long? = null,
    val source: String? = null
) {
    override fun toString() = "CompanyRucLookup(datos omitidos)"
}

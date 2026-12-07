package com.gymvip.mobile.features.gyms

import gymvip_mobile.composeapp.generated.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi

internal interface UbigeoOption {
    val code: String
    val name: String
}

@Serializable
internal data class UbigeoDepartment(
    override val code: String,
    override val name: String,
    val provinces: List<UbigeoProvince>
) : UbigeoOption

@Serializable
internal data class UbigeoProvince(
    override val code: String,
    override val name: String,
    val districts: List<UbigeoDistrict>
) : UbigeoOption

@Serializable
internal data class UbigeoDistrict(override val code: String, override val name: String) : UbigeoOption

@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadCompanyUbigeo(): List<UbigeoDepartment> = try {
    Json.decodeFromString(Res.readBytes("files/peru_ubigeo.json").decodeToString())
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    emptyList()
}

internal data class UbigeoSelection(
    val departmentCode: String? = null,
    val provinceCode: String? = null,
    val districtCode: String? = null
) {
    fun department(catalog: List<UbigeoDepartment>) = catalog.firstOrNull { it.code == departmentCode }
    fun province(catalog: List<UbigeoDepartment>) = department(catalog)?.provinces?.firstOrNull { it.code == provinceCode }
    fun district(catalog: List<UbigeoDepartment>) = province(catalog)?.districts?.firstOrNull { it.code == districtCode }
    fun selectDepartment(code: String) = if (departmentCode == code) this else UbigeoSelection(code)
    fun selectProvince(code: String) = if (provinceCode == code) this else copy(provinceCode = code, districtCode = null)
    fun selectDistrict(code: String) = copy(districtCode = code)
}

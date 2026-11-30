@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
package com.gymvip.mobile.data.remote.dto

import com.gymvip.mobile.domain.model.normalizedAccountRoles
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import kotlinx.serialization.Serializable

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String
)

@Serializable
data class LoginResponseDto(
    val token: String? = null,
    val id: String? = null,
    val accountId: String? = null,
    val email: String = "",
    val roles: List<String> = emptyList(),
    val permissions: List<String>? = null,
    val organizationId: String? = null,
    @kotlinx.serialization.json.JsonNames("primaryBranchId") val branchId: String? = null,
    val expiresAt: String? = null,
    val mfaRequired: Boolean = false,
    val directoryOnly: Boolean = false,
    val firstAccessPasswordRequired: Boolean = false,
    val mfaEnrollmentRequired: Boolean = false,
    val challengeToken: String? = null,
    val message: String? = null
) {
    val resolvedAccountId: String
        get() = accountId ?: id ?: ""
}

@Serializable
data class MfaLoginVerifyRequestDto(
    val challengeToken: String,
    val code: String
)

@Serializable
data class ActivationRequestDto(
    val activationToken: String,
    val newPassword: String
)

@Serializable
data class PasswordResetRequestDto(
    val email: String
)

@Serializable
data class PasswordResetResponseDto(
    val message: String
)

@Serializable
data class PasswordResetConfirmRequestDto(
    val token: String,
    val newPassword: String
)

@Serializable
data class PasswordResetConfirmResponseDto(
    val message: String
)

@Serializable
data class AccountDeletionResultDto(
    val trackingCode: String,
    val status: String,
    val message: String,
    val legalTerm: String,
    val registeredAtUtc: String? = null,
    val accessRevoked: Boolean = true,
    val sessionsPurged: Boolean = true
)

@Serializable
data class ErrorResponseDto(
    val timestamp: String? = null,
    val status: Int? = null,
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    val path: String? = null,
    val correlationId: String? = null
)


@Serializable
data class CurrentUserDto(
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val directoryOnly: Boolean = false,
    val firstAccessPasswordRequired: Boolean = false,
    val mfaEnrollmentRequired: Boolean = false,
    val email: String = "",
    val roles: List<JsonElement> = emptyList(),
    val permissions: List<String>? = null,
    val organizationId: String? = null,
    @kotlinx.serialization.json.JsonNames("primaryBranchId") val branchId: String? = null
) {
    fun normalizedRoles(): List<String> = roles.mapNotNull { role ->
        when (role) {
            is JsonPrimitive -> role.contentOrNull
            is JsonObject -> role["authority"]?.jsonPrimitive?.contentOrNull
            else -> null
        }
    }.normalizedAccountRoles()
}

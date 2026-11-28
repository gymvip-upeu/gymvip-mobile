package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.repository.AuthRepository

class ActivateAccountUseCase(private val authRepository: AuthRepository) {
    suspend operator fun invoke(token: String, newPassword: String, confirmPassword: String): Result<Unit> {
        val trimmedToken = token.trim()
        if (trimmedToken.isBlank()) {
            return Result.failure(AppError.Validation("El código del enlace de activación es obligatorio"))
        }
        if (!MemberPasswordPolicy.isValid(newPassword)) {
            return Result.failure(AppError.Validation(MemberPasswordPolicy.HINT))
        }
        if (newPassword != confirmPassword) {
            return Result.failure(AppError.Validation("Las contraseñas no coinciden"))
        }
        return authRepository.activateAccount(trimmedToken, newPassword)
    }
}

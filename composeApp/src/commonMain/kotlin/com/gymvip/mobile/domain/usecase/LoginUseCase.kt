package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.domain.repository.AuthRepository

class LoginUseCase(private val authRepository: AuthRepository) {
    suspend operator fun invoke(email: String, password: String): Result<MemberProfile> {
        val trimmedEmail = email.trim()
        val isDni = Regex("[0-9]{8}").matches(trimmedEmail)
        val isMemberCode = Regex("[A-Za-z]{2,10}-[A-Za-z0-9]{4,32}").matches(trimmedEmail)
        if (trimmedEmail.isBlank() || trimmedEmail.length > 254 ||
            (!trimmedEmail.contains("@") && !isDni && !isMemberCode)) {
            return Result.failure(AppError.Validation("Ingresa tu correo verificado, DNI de ocho dígitos o código de socio."))
        }
        if (password.isBlank()) {
            return Result.failure(AppError.Validation("La contraseña no puede estar vacía"))
        }
        return authRepository.login(trimmedEmail, password)
    }
}

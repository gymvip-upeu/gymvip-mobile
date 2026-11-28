package com.gymvip.mobile.domain.usecase

/** Reglas iguales a AccountPasswordPolicy del backend. */
object MemberPasswordPolicy {
    const val HINT = "Usa 12 caracteres o más, con mayúsculas, minúsculas y números. Máximo 72 bytes."

    fun isValid(password: String): Boolean =
        password.length >= 12 &&
            password.encodeToByteArray().size <= 72 &&
            password.any { it in 'A'..'Z' } &&
            password.any { it in 'a'..'z' } &&
            password.any { it in '0'..'9' }
}

package com.gymvip.mobile.domain.model

private fun Char.isCombiningMark(): Boolean = code in 0x0300..0x036F

private fun Char.isNameCharacter(): Boolean =
    isLetter() || isCombiningMark() || this == ' ' || this == '-' || this == '\'' || this == '’' || this == '.'

fun sanitizePersonName(value: String): String = value.filter { it.isNameCharacter() }.take(100)

fun isValidPersonName(value: String): Boolean {
    val name = value.trim()
    return name.isNotEmpty() && name.length <= 100 && name.first().isLetter() && name.all { it.isNameCharacter() }
}

fun sanitizeContactPhone(value: String): String {
    val result = StringBuilder()
    for (char in value) {
        when {
            char in '0'..'9' || char == ' ' || char == '-' -> if (result.length < 20) result.append(char)
            char == '+' && result.isEmpty() -> result.append(char)
        }
    }
    return result.toString()
}

fun isValidContactPhone(value: String): Boolean {
    val phone = value.trim()
    if (phone.isEmpty()) return true
    if (phone.length !in 7..20 || phone.drop(1).contains('+')) return false
    val firstDigit = if (phone.first() == '+') phone.getOrNull(1) else phone.first()
    if (firstDigit !in '0'..'9' || phone.last() !in '0'..'9') return false
    if (phone.any { it !in '0'..'9' && it != '+' && it != ' ' && it != '-' }) return false
    return phone.count { it in '0'..'9' } in 7..15
}

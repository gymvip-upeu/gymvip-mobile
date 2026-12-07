package com.gymvip.mobile.presentation.component

import kotlin.test.Test
import kotlin.test.assertEquals

class AvatarSeedTest {
    @Test
    fun portableHashSelectionPreservesExistingAvatarsIncludingMinimumIntHash() {
        // Reflection stays in jvmTest; production selection remains common and private.
        val resolve = Class.forName("com.gymvip.mobile.presentation.component.AvatarGeneratorKt")
            .getDeclaredMethod("resolveAvatarFromSeed", String::class.java).apply { isAccessible = true }
        assertEquals(Int.MIN_VALUE, "polygenelubricants".hashCode())
        for ((seed, expectedId) in listOf(
            "" to "atleta_vip", "   " to "atleta_vip", "a" to "halcon_rayo",
            "b" to "corona_gold", "negative-seed" to "escudo_power",
            "example-account" to "medalla_honor", "polygenelubricants" to "atleta_vip"
        )) {
            assertEquals(expectedId, (resolve.invoke(null, seed) as AvatarOption).id)
        }
    }
}

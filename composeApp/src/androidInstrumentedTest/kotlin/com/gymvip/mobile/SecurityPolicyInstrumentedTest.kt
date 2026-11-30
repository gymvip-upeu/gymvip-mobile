package com.gymvip.mobile

import android.content.pm.ApplicationInfo
import android.security.NetworkSecurityPolicy
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ejecutar contra ambas variantes; no prueba transferencias OEM reales. */
class SecurityPolicyInstrumentedTest {
    @Test
    fun installedApplicationDisablesBackup() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationInfo
        assertEquals(0, app.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun installedNetworkPolicyOnlyAllowsCleartextInDebug() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationInfo
        val debug = app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val policy = NetworkSecurityPolicy.getInstance()
        listOf("10.0.2.2", "127.0.0.1", "localhost", "gymvip-backend.onrender.com").forEach { host ->
            assertEquals("Política HTTP para $host", debug, policy.isCleartextTrafficPermitted(host))
        }
    }
}

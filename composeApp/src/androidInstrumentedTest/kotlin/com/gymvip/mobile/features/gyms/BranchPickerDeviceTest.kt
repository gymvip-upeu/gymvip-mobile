package com.gymvip.mobile.features.gyms

import android.content.Intent
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.gymvip.mobile.MainActivity
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.data.sync.NetworkConnectionState
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import com.gymvip.mobile.presentation.theme.GymVipTheme
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class BranchPickerDeviceTest {
    private class FixtureSession : SecureTokenStore {
        override suspend fun getAccountId() = "qa-member"
        override suspend fun getAccessToken() = "qa-token"
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {}
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }

    @Test fun assignedUnpublishedBranchCanBeChosenAndConfirmedOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val priorUrl = GymVipHttpClient.baseUrl
        GymVipHttpClient.baseUrl = "https://branch-device.example.test"
        NetworkConnectionState.update(true)
        val session = FixtureSession()
        val driver = AndroidSqliteDriver(GymVipDatabase.Schema, context, null)
        val config = ConfigRepositoryImpl(GymVipDatabase(driver))
        runBlocking { config.setActiveAccount("qa-member") }
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("Bearer qa-token", request.headers[HttpHeaders.Authorization])
            val json = when (request.url.encodedPath) {
                "/api/v1/enterprise/branches" -> """[{"id":"qa-branch","name":"Sede de prueba","address":"Dirección ficticia 100","district":"Centro","city":"Lima","scheduleSummary":"Lunes a sábado · 6:00–22:00","status":"ACTIVO","published":false}]"""
                "/api/v1/preferences" -> """{"preferredBranchId":"qa-branch","showGuides":false,"experienceMode":"COMPACT"}"""
                else -> error("Unexpected branch route")
            }
            respond(json, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        val repository = BranchSelectionRepository(EnterpriseTrainingApi(client), GymVipDatabase(driver), config, session)
        val selected = CountDownLatch(1)
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        val args = InstrumentationRegistry.getArguments()
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    GymVipTheme(themePreference = args.getString("qaTheme", "DARK"),
                        fontScale = args.getString("qaFontScale", "1.0").toFloat(), showGuides = false) {
                        BranchPickerScreen("qa-member", "qa-branch", repository, { selected.countDown() }, {})
                    }
                }
            }
            instrumentation.waitForIdleSync()
            val deadline = System.currentTimeMillis() + 10000
            var choose: AccessibilityNodeInfo? = null
            while (choose == null && System.currentTimeMillis() < deadline) {
                choose = find(instrumentation.uiAutomation.rootInActiveWindow, "Elegir esta sede")
                if (choose == null) Thread.sleep(150)
            }
            assertNotNull("Assigned unpublished branch must appear", choose)
            instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                File(context.getExternalFilesDir(null), "branch-picker-qa.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
            var actionNode = choose
            while (actionNode != null && !actionNode.isClickable) actionNode = actionNode.parent
            assertTrue(actionNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
            assertTrue("Navigation continues only after confirmation", selected.await(8, TimeUnit.SECONDS))
            assertEquals("Sede de prueba", runBlocking { config.getPreferredBranchName().first() })
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
            client.close(); driver.close(); GymVipHttpClient.baseUrl = priorUrl
        }
    }
    private fun find(node: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString() == text) return node
        repeat(node.childCount) { index -> find(node.getChild(index), text)?.let { return it } }
        return null
    }
}

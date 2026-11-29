package com.gymvip.mobile.features.saas

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.repository.LegalConsentRepositoryImpl
import com.gymvip.mobile.domain.model.CURRENT_TERMS_VERSION
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LegalConsentVersionTest {
    @Test
    fun submitsTheDisplayedVersionAndPersistsTheServerAcknowledgement() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val db = GymVipDatabase(driver)
        var payload = ""
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            payload = (request.body as TextContent).text
            respond("""{"termsAccepted":true,"privacyAcknowledged":true,"whatsappConsent":false,"documentVersion":"v2.1-2026-11-29","acceptedAt":"2026-11-29T10:00:00Z"}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val repository = LegalConsentRepositoryImpl(MemberApi(client), db)
            val consent = repository.submitConsent("account-1", true, true, false).getOrThrow()
            assertEquals(CURRENT_TERMS_VERSION, Json.parseToJsonElement(payload).jsonObject.getValue("documentVersion").jsonPrimitive.content)
            assertEquals(CURRENT_TERMS_VERSION, consent.documentVersion)
            assertEquals("2026-11-29T10:00:00Z",
                db.gymVipDatabaseQueries.selectConsentByAccountId("account-1").executeAsOne().acceptedAt)
        } finally { client.close(); driver.close() }
    }

    @Test
    fun failedSubmissionKeepsPreviouslyConfirmedConsentIntact() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val db = GymVipDatabase(driver)
        db.gymVipDatabaseQueries.insertOrReplaceConsent("account-1", 1, 1, 0, "v1.0", "2026-11-01T10:00:00Z")
        val client = GymVipHttpClient.create(engine = MockEngine {
            respond("""{"message":"Servicio no disponible."}""", HttpStatusCode.ServiceUnavailable,
                headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val repository = LegalConsentRepositoryImpl(MemberApi(client), db)
            assertTrue(repository.submitConsent("account-1", true, true, true).isFailure)
            val stored = db.gymVipDatabaseQueries.selectConsentByAccountId("account-1").executeAsOne()
            assertEquals("v1.0", stored.documentVersion)
            assertEquals(0L, stored.whatsappConsent)
            assertEquals("2026-11-01T10:00:00Z", stored.acceptedAt)
        } finally { client.close(); driver.close() }
    }
}

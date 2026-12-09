package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.content.TextContent
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.*

class OwnLoyaltyRepositoryTest {
    private val account="11111111-1111-4111-8111-111111111111"
    private fun payload()="""{
        "accountId":"$account","clientId":"22222222-2222-4222-8222-222222222222",
        "organizationId":"33333333-3333-4333-8333-333333333333","branchId":"44444444-4444-4444-8444-444444444444",
        "branchName":"Sede QA","generatedAt":"2026-12-09T14:00:00Z","enrolled":false,
        "pointsBalance":0,"lifetimePoints":0,"tierLevel":"BRONCE","revision":0,"canManage":true,
        "history":[],"hasMore":false,"policyVersion":"LOYALTY_V1",
        "progress":{"policyVersion":"LOYALTY_LEVELS_V1","derivedTier":"BRONCE","registeredTierMatches":true,
                    "floorPoints":0,"nextLevelPoints":500,"remainingPoints":500,"basisPoints":0},
        "campaigns":{"preference":{"enabled":false,"revision":0,"policyVersion":"CRM_IN_APP_V1"},"items":[],"hasMore":false}
    }"""
    private fun database(driver:JdbcSqliteDriver):GymVipDatabase {
        GymVipDatabase.Schema.create(driver);return GymVipDatabase(driver)
    }
    private fun key()="own_loyalty_snapshot_v1:"+GymVipHttpClient.baseUrl.trimEnd('/')

    @Test fun validMemberLoadsAndCachesItsOwnSnapshot()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
        var requests=0
        val client=GymVipHttpClient.create(MockEngine {
            requests++;assertEquals("Bearer fixture-session",it.headers[HttpHeaders.Authorization])
            respond(payload(),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        },tokenStore=session,enableLogging=false)
        try {
            val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
            val result=repository.load(account)
            assertTrue(result.isSuccess);assertEquals(account,result.getOrThrow().accountId);assertEquals(1,requests)
            assertNotNull(db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOneOrNull())
        } finally { client.close();driver.close() }
    }

    @Test fun missingRolesCannotReadOrWriteASnapshot()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
        session.roles=emptyList();var requests=0
        val client=GymVipHttpClient.create(MockEngine {
            requests++;respond(payload(),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        },tokenStore=session,enableLogging=false)
        try {
            val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
            val result=repository.load(account)
            assertTrue(result.isFailure,"An unresolved role set must not become member access")
            assertIs<AppError.Unauthorized>(result.exceptionOrNull());assertEquals(0,requests)
            assertNull(db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOneOrNull())
        } finally { client.close();driver.close() }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun losingRolesWhileBodyIsPendingPreservesThePreviousSnapshot()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
        db.gymVipDatabaseQueries.upsertPreference(account,key(),"previous-snapshot-marker")
        val headersSeen=CompletableDeferred<Unit>();val body=ByteChannel(autoFlush=true)
        val parent=GymVipHttpClient.create(MockEngine {
            respond(body,HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        },tokenStore=session,enableLogging=false)
        val client=parent.config { install(createClientPlugin("ObserveLoyaltyResponseHeaders") {onResponse {headersSeen.complete(Unit)}}) }
        try {
            val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
            val pending=async {repository.load(account)}
            headersSeen.await();runCurrent();assertFalse(pending.isCompleted)
            session.roles=emptyList()
            body.writeStringUtf8(payload());body.flushAndClose()
            val result=pending.await()
            assertTrue(result.isFailure,"Role loss must invalidate the held response")
            assertIs<AppError.Unauthorized>(result.exceptionOrNull())
            assertEquals("previous-snapshot-marker",db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOne())
        } finally { body.cancel(IllegalStateException("Fixture finished"));client.close();parent.close();driver.close() }
    }

    @Test fun staffAndMixedRolesCannotUseMemberSnapshots()=runTest {
        for (roles in listOf(listOf("SUPER_ADMIN"),listOf("CLIENTE","RECEPCION"))) {
            val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
            session.roles=roles;var requests=0
            val client=GymVipHttpClient.create(MockEngine {
                requests++;respond(payload(),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            },tokenStore=session,enableLogging=false)
            try {
                val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
                assertIs<AppError.Unauthorized>(repository.load(account).exceptionOrNull())
                assertIs<AppError.Unauthorized>(repository.cached(account).exceptionOrNull())
                assertIs<AppError.Unauthorized>(repository.pending(account).exceptionOrNull())
                assertEquals(0,requests)
            } finally {client.close();driver.close()}
        }
    }

    @Test fun authorizationFailuresClearOnlyTheCurrentAccountSnapshot()=runTest {
        for (status in listOf(HttpStatusCode.Unauthorized,HttpStatusCode.Forbidden)) {
            val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
            db.gymVipDatabaseQueries.upsertPreference(account,key(),payload())
            db.gymVipDatabaseQueries.upsertPreference("other-account",key(),"other-marker")
            val client=GymVipHttpClient.create(MockEngine {
                respond("{}",status,headersOf(HttpHeaders.ContentType,"application/json"))
            },tokenStore=session,enableLogging=false)
            try {
                val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
                val failure=repository.load(account).exceptionOrNull()
                if (status==HttpStatusCode.Unauthorized) assertIs<AppError.Unauthorized>(failure) else assertIs<AppError.Forbidden>(failure)
                assertNull(db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOneOrNull())
                assertEquals("other-marker",db.gymVipDatabaseQueries.selectPreference("other-account",key()).executeAsOne())
            } finally {client.close();driver.close()}
        }
    }

    @Test fun serverFailureUsesReadOnlyCacheButUnknownRolesCannotReuseIt()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
        db.gymVipDatabaseQueries.upsertPreference(account,key(),payload());var requests=0
        val client=GymVipHttpClient.create(MockEngine {
            requests++;respond("{}",HttpStatusCode.ServiceUnavailable,headersOf(HttpHeaders.ContentType,"application/json"))
        },tokenStore=session,enableLogging=false)
        try {
            val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
            val cached=repository.load(account).getOrThrow()
            assertTrue(cached.isCached)
            assertIs<AppError.Validation>(repository.enroll(account,cached,true,true).exceptionOrNull())
            val baseline=requests
            session.roles=emptyList()
            assertIs<AppError.Unauthorized>(repository.cached(account).exceptionOrNull())
            assertIs<AppError.Unauthorized>(repository.load(account).exceptionOrNull())
            assertEquals(baseline,requests)
            assertEquals(payload(),db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOne())
        } finally {client.close();driver.close()}
    }

    @Test fun uncertainCommandsRecoverTheExactActionAndBody()=runTest {
        for (campaigns in listOf(false,true)) {
            val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY);val db=database(driver);val session=Session(account)
            val sent=mutableListOf<Pair<String,String>>()
            var accept=false
            val client=GymVipHttpClient.create(MockEngine { request ->
                if (request.method.value=="GET") respond(payload(),HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                else {
                    val text=(request.body as TextContent).text
                    sent+=request.url.encodedPath to text
                    val command=Json.parseToJsonElement(text).jsonObject
                    if (!accept) respond("{}",HttpStatusCode.ServiceUnavailable,headersOf(HttpHeaders.ContentType,"application/json"))
                    else respond("""{"requestId":"${command.getValue("requestId").jsonPrimitive.content}","clientId":"${command.getValue("expectedClientId").jsonPrimitive.content}","revision":1}""",
                        HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
                }
            },tokenStore=session,enableLogging=false)
            try {
                val repository=OwnLoyaltyRepositoryImpl(MemberApi(client,GymVipHttpClient.baseUrl),db,session)
                val snapshot=repository.load(account).getOrThrow()
                val result=if(campaigns) repository.campaignConsent(account,snapshot,true,true) else repository.enroll(account,snapshot,true,true)
                assertIs<AppError.Sync>(result.exceptionOrNull())
                assertEquals(if(campaigns) "CAMPAIGNS" else "ENROLL",repository.pending(account).getOrThrow()?.action)
                assertIs<AppError.Sync>(repository.enroll(account,snapshot,true,true).exceptionOrNull())
                assertEquals(1,sent.size)
                val storedKey="own_loyalty_pending_v1:"+GymVipHttpClient.baseUrl.trimEnd('/')
                val stored=db.gymVipDatabaseQueries.selectPreference(account,storedKey).executeAsOne()
                session.roles=emptyList()
                assertIs<AppError.Unauthorized>(repository.recover(account).exceptionOrNull())
                assertEquals(1,sent.size)
                assertEquals(stored,db.gymVipDatabaseQueries.selectPreference(account,storedKey).executeAsOne())
                session.roles=listOf("CLIENTE");accept=true
                assertTrue(repository.recover(account).isSuccess)
                assertEquals(2,sent.size);assertEquals(sent[0],sent[1])
                assertEquals(if(campaigns) "/api/v1/member-app/crm-campaign-consent" else "/api/v1/member-app/loyalty/commands",sent[0].first)
                assertNull(repository.pending(account).getOrThrow())
                assertNull(db.gymVipDatabaseQueries.selectPreference(account,key()).executeAsOneOrNull())
            } finally {client.close();driver.close()}
        }
    }

    private class Session(var account:String):SecureTokenStore {
        var token="fixture-session";var roles:List<String> = listOf("CLIENTE")
        override suspend fun saveTokens(accessToken:String,refreshToken:String?,accountId:String)=Unit
        override suspend fun getAccessToken()=token
        override suspend fun getAccountRoles()=roles
        override suspend fun getRefreshToken():String?=null
        override suspend fun getAccountId()=account
        override suspend fun clear()=Unit
        override suspend fun saveRememberedIdentifier(identifier:String)=Unit
        override suspend fun getRememberedIdentifier():String?=null
        override suspend fun clearRememberedIdentifier()=Unit
    }
}

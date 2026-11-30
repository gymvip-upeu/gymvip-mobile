package com.gymvip.mobile.features.staff

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.*
import com.gymvip.mobile.data.repository.AuthRepositoryImpl
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class StaffAccessIntegrationTest {
    @Test fun freshStaffLoginLoadsPermissionsAndAssignedBranchBeforeEnteringWorkspace()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val client=GymVipHttpClient.create(engine=MockEngine { request ->
            val response=when(request.url.encodedPath){
                "/api/v1/auth/login" -> """{"token":"test-token","id":"staff-id","email":"staff@example.test","roles":["GERENTE_SEDE"]}"""
                "/api/v1/auth/me" -> """{"email":"staff@example.test","firstName":"Responsable","lastName":"Local","roles":["GERENTE_SEDE"],"permissions":["employees.read","members.read"],"organizationId":"org-id","primaryBranchId":"branch-id"}"""
                else -> error("El personal no debe consultar endpoints de socio: ${request.url}")
            }
            respond(response,HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        },enableLogging=false)
        try {
            val repository=AuthRepositoryImpl(AuthApi(client),MemberApi(client),MemoryTokenStore(),GymVipDatabase(driver))
            val profile=repository.login("staff@example.test","ExamplePassword123!").getOrThrow()
            assertEquals("branch-id",profile.branchId)
            assertEquals("org-id",profile.organizationId)
            assertEquals(listOf("employees.read","members.read"),profile.permissions)
            assertEquals("Responsable Local",profile.fullName)
        }finally{client.close();driver.close()}
    }
    @Test fun retryingMembershipSaleUsesSameIdempotencyKey()=runTest {
        val keys=mutableListOf<String?>()
        val client=GymVipHttpClient.create(engine=MockEngine{request->keys+=request.headers["Idempotency-Key"];respond("{}",HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))},enableLogging=false)
        try {
            val api=StaffApi(client)
            val body=payload("clientId" to "client-id","quoteFingerprint" to "a".repeat(64))
            api.post("memberships/sales",body);api.post("memberships/sales",body)
            assertEquals(keys[0],keys[1]);assertNotNull(keys[0]);assertTrue(keys[0]!!.length in 8..100)
        }finally{client.close()}
    }
}
private class MemoryTokenStore:SecureTokenStore {
    private var token:String?=null
    override suspend fun saveTokens(accessToken:String,refreshToken:String?,accountId:String){token=accessToken}
    override suspend fun getAccessToken()=token
    override suspend fun getRefreshToken():String?=null
    override suspend fun getAccountId():String?="staff-id"
    override suspend fun clear(){token=null}
    override suspend fun saveRememberedIdentifier(identifier:String){}
    override suspend fun getRememberedIdentifier():String?=null
    override suspend fun clearRememberedIdentifier(){}
}

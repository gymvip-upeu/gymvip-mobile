package com.gymvip.mobile.features.staff

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.*
import com.gymvip.mobile.data.repository.AuthRepositoryImpl
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import com.gymvip.mobile.domain.repository.AuthState
import kotlinx.serialization.json.Json
import kotlin.test.*

class StaffAccessIntegrationTest {
    @Test fun freshStaffLoginLoadsPermissionsAndAssignedBranchBeforeEnteringWorkspace()=runTest {
        val driver=JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        var serverFirstName="Responsable"
        val client=GymVipHttpClient.create(engine=MockEngine { request ->
            val response=when(request.url.encodedPath){
                "/api/v1/auth/login" -> """{"token":"test-token","id":"staff-id","email":"staff@example.test","roles":["GERENTE_SEDE"]}"""
                "/api/v1/auth/me" -> """{"email":"staff@example.test","firstName":"$serverFirstName","lastName":"Local","roles":["GERENTE_SEDE"],"permissions":["employees.read","members.read"],"organizationId":"org-id","primaryBranchId":"branch-id"}"""
                else -> error("El personal no debe consultar endpoints de socio: ${request.url}")
            }
            respond(response,HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        },enableLogging=false)
        try {
            val store=MemoryTokenStore()
            val database=GymVipDatabase(driver)
            val repository=AuthRepositoryImpl(AuthApi(client),MemberApi(client),store,database)
            val profile=repository.login("staff@example.test","ExamplePassword123!").getOrThrow()
            assertEquals("branch-id",profile.branchId)
            assertEquals("org-id",profile.organizationId)
            assertEquals(listOf("employees.read","members.read"),profile.permissions)
            assertEquals("Responsable Local",profile.fullName)
            serverFirstName="Nombre actualizado"
            val restored=AuthRepositoryImpl(AuthApi(client),MemberApi(client),store,database)
            assertTrue(restored.checkExistingSession())
            val session=assertIs<AuthState.Authenticated>(restored.getAuthState().first())
            assertEquals("Nombre actualizado Local",session.profile.fullName)
            assertEquals("branch-id",session.profile.branchId)
            assertEquals("Nombre actualizado",database.gymVipDatabaseQueries.selectProfileByAccountId("staff-id").executeAsOne().firstName)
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
    @Test fun editingPickupCodeInvalidatesTicketAndIgnoresLateResponse() {
        val selection=PickupTicketSelection()
        val ticketA=Json.parseToJsonElement("""{"pickupToken":"ticket-a","clientName":"Titular A"}""")
        selection.editCode("ticket-a")
        selection.acceptTicket("ticket-a",ticketA)
        assertNotNull(selection.ticket)
        selection.editCode("ticket-b")
        assertNull(selection.ticket)
        selection.acceptTicket("ticket-a",ticketA)
        assertNull(selection.ticket,"Una respuesta tardía no puede autorizar otro código")
    }
    @Test fun pickupResponseMustMatchCodeThatWasInspected() {
        val selection=PickupTicketSelection()
        selection.editCode("ticket-b")
        selection.acceptTicket("ticket-b",Json.parseToJsonElement("""{"pickupToken":"ticket-a"}"""))
        assertNull(selection.ticket)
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

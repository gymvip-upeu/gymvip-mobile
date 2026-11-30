package com.gymvip.mobile.features.staff

import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

internal fun JsonElement.field(name: String): String = (this as? JsonObject)?.get(name)?.let {
    (it as? JsonPrimitive)?.contentOrNull
}.orEmpty()
internal fun JsonElement.number(name: String): Int = field(name).toIntOrNull() ?: 0
internal fun JsonElement.rows(): List<JsonElement> = when(this) {
    is JsonArray -> toList()
    is JsonObject -> (get("content") as? JsonArray)?.toList() ?: (get("items") as? JsonArray)?.toList() ?: emptyList()
    else -> emptyList()
}
internal fun payload(vararg fields: Pair<String, String>): JsonObject = buildJsonObject { fields.forEach { (key,value) -> put(key,value) } }

/** Uses the authenticated HTTP client. Scope and authorization remain server decisions. */
class StaffApi(private val client: HttpClient) {
    suspend fun reportFile(from: String,to: String,format: String): ByteArray {
        require(format in listOf("pdf","xlsx"))
        val response=client.get("${GymVipHttpClient.baseUrl}/api/v1/reports/export") { parameter("from",from);parameter("to",to);parameter("format",format);parameter("metrics","memberRegistrations,attendance,membershipPaymentsPen,supplementOrders,lowStock") }
        if(!response.status.isSuccess())throw GymVipHttpClient.parseResponseError(response)
        return response.body()
    }
    suspend fun get(path: String): JsonElement = request(HttpMethod.Get,path)
    suspend fun post(path: String, body: JsonObject = JsonObject(emptyMap())): JsonElement = request(HttpMethod.Post,path,body)
    suspend fun patch(path: String, body: JsonObject): JsonElement = request(HttpMethod.Patch,path,body)
    suspend fun put(path: String, body: JsonObject): JsonElement = request(HttpMethod.Put,path,body)
    private suspend fun request(method: HttpMethod, path: String, body: JsonObject? = null): JsonElement {
        val response=client.request("${GymVipHttpClient.baseUrl}/api/v1/$path") {
            this.method=method
            if (method == HttpMethod.Post && path == "memberships/sales" && body != null) {
                // A retry of the same quote must not create a second payment.
                header("Idempotency-Key", "staff-${body.field("clientId")}-${body.field("quoteFingerprint").take(40)}")
            }
            if(body!=null) { contentType(ContentType.Application.Json); setBody(body) }
        }
        if(!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        val text=response.bodyAsText()
        return if(text.isBlank()) JsonNull else Json.parseToJsonElement(text)
    }
}

internal fun staffError(error: Exception): String {
    if(error is CancellationException) throw error
    return error.message?.takeIf { it.isNotBlank() }?.take(350) ?: "No se pudo completar la operación. Intenta nuevamente."
}

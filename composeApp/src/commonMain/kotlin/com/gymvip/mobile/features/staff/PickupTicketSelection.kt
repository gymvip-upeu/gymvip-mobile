package com.gymvip.mobile.features.staff

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonElement

/** A delivery confirmation must refer to the ticket that was actually inspected. */
internal class PickupTicketSelection {
    var code by mutableStateOf("")
        private set
    var ticket by mutableStateOf<JsonElement?>(null)
        private set

    fun editCode(value: String) {
        code=value
        ticket=null
    }

    fun acceptTicket(queriedCode: String, response: JsonElement) {
        if(code.trim()==queriedCode && response.field("pickupToken")==queriedCode) ticket=response
    }
}

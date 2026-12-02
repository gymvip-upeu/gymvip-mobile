package com.gymvip.mobile.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** null means that the platform has not reported connectivity yet. HTTP remains authoritative. */
object NetworkConnectionState {
    private val _online = MutableStateFlow<Boolean?>(null)
    val online = _online.asStateFlow()
    fun update(online: Boolean) { _online.value = online }
}

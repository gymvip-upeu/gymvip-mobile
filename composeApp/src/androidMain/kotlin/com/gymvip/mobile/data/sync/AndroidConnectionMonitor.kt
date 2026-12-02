package com.gymvip.mobile.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Registered once by the Application, independent of Firebase and push permissions. */
fun monitorCartConnection(context: Context) {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    fun publish() {
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        NetworkConnectionState.update(capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
    }
    publish()
    manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = publish()
        override fun onLost(network: Network) = publish()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = publish()
    })
}

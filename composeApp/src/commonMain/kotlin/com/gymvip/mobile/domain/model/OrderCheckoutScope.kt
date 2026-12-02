package com.gymvip.mobile.domain.model

import io.ktor.http.Url

/** Internal storage scope. No credential or private customer text belongs in this key. */
data class OrderCheckoutScope(val accountId: String, val backendOrigin: String) {
    init {
        require(accountId.isNotBlank())
        require(backendOrigin == originOf(backendOrigin))
    }

    fun matchesBackend(backendUrl: String): Boolean =
        runCatching { backendOrigin == originOf(backendUrl) }.getOrDefault(false)

    companion object {
        fun fromBackend(accountId: String, backendUrl: String) = OrderCheckoutScope(accountId, originOf(backendUrl))

        private fun originOf(value: String): String {
            val url = Url(value)
            require(url.protocol.name in setOf("http", "https") && url.host.isNotBlank())
            require(url.user.isNullOrEmpty() && url.password.isNullOrEmpty())
            require(url.parameters.isEmpty() && url.fragment.isEmpty())
            require(url.encodedPath.isEmpty() || url.encodedPath == "/")
            val host = url.host.lowercase().let { if (':' in it && !it.startsWith('[')) "[$it]" else it }
            val port = if (url.port == url.protocol.defaultPort) "" else ":${url.port}"
            return "${url.protocol.name}://$host$port"
        }
    }
}

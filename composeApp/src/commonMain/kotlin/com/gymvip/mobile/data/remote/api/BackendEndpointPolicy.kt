package com.gymvip.mobile.data.remote.api

import io.ktor.http.Url

/** A release uses its signed build configuration, never a saved debug override. */
object BackendEndpointPolicy {
    fun resolve(buildUrl: String, development: Boolean, override: String?, localQa: Boolean = false): String {
        val candidate = (if (development && !localQa) override ?: buildUrl else buildUrl).trim().trimEnd('/')
        val url = Url(candidate)
        require(url.protocol.name in setOf("http", "https"))
        require(development || url.protocol.name == "https")
        require(url.user.isNullOrEmpty() && url.password.isNullOrEmpty())
        require(url.parameters.isEmpty() && url.fragment.isEmpty())
        require(url.encodedPath.isEmpty() || url.encodedPath == "/")
        if (localQa) {
            require(development && url.protocol.name == "http")
            require(url.host in setOf("127.0.0.1", "10.0.2.2") && url.specifiedPort in 1..65535)
        }
        return candidate
    }

    fun authorized(request: Url, configured: String): Boolean {
        val server = Url(configured)
        return request.protocol == server.protocol &&
            request.host.equals(server.host, ignoreCase = true) && request.port == server.port
    }
}

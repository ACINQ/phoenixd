package fr.acinq.phoenixd.api

import io.ktor.http.*
import io.ktor.server.application.*

/** Returns true if a browser tells us that this request was made by another web site. */
fun ApplicationCall.isCrossSite(): Boolean {
    // modern browsers tell us where the request comes from
    request.headers["Sec-Fetch-Site"]?.let { return it.lowercase() != "same-origin" && it.lowercase() != "none" }
    // older browsers send an origin with cross-site requests that change data
    val origin = request.headers[HttpHeaders.Origin] ?: return false
    val originUrl = runCatching { Url(origin) }.getOrNull() ?: return true // e.g. "null" for sandboxed pages
    val host = request.headers[HttpHeaders.Host] ?: return true
    val hostUrl = runCatching { Url("${originUrl.protocol.name}://$host") }.getOrNull() ?: return true
    return originUrl.host.lowercase() != hostUrl.host.lowercase() || originUrl.port != hostUrl.port
}

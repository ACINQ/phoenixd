package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import io.ktor.client.plugins.websocket.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BrowserRequestsTestsCommon {

    private suspend fun ApplicationTestBuilder.createInvoice(withCredentials: Boolean, vararg headers: Pair<String, String>): HttpResponse =
        client.submitForm("/createinvoice", parameters { append("description", "test invoice") }) {
            if (withCredentials) basicAuth("", FULL_ACCESS_PASSWORD)
            headers.forEach { (name, value) -> header(name, value) }
        }

    @Test
    fun `reject requests made from a browser`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // a form posted by another web site, with or without credentials cached by the browser
        assertEquals(HttpStatusCode.Unauthorized, createInvoice(withCredentials = true, HttpHeaders.Origin to "https://evil.com").status)
        assertEquals(HttpStatusCode.Unauthorized, createInvoice(withCredentials = false, HttpHeaders.Origin to "https://evil.com").status)
        // sandboxed pages, and pages loaded from data: or file: urls, send an opaque origin
        assertEquals(HttpStatusCode.Unauthorized, createInvoice(withCredentials = true, HttpHeaders.Origin to "null").status)
        // same-origin requests are rejected too: the api is not meant to be used from a browser
        assertEquals(HttpStatusCode.Unauthorized, createInvoice(withCredentials = true, HttpHeaders.Origin to "http://localhost", HttpHeaders.Host to "localhost").status)
        node.close()
    }

    @Test
    fun `websockets opened from a browser must provide the password explicitly`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        val client = createClient { install(WebSockets) }
        suspend fun connects(block: HttpRequestBuilder.() -> Unit): Boolean = runCatching { client.webSocket("/websocket", request = block) {} }.isSuccess
        // with credentials cached by the browser
        assertFalse(connects { basicAuth("", FULL_ACCESS_PASSWORD); header(HttpHeaders.Origin, "https://evil.com") })
        // with the password provided explicitly by the web page
        assertTrue(connects { header(HttpHeaders.Origin, "https://evil.com"); header(HttpHeaders.SecWebSocketProtocol, FULL_ACCESS_PASSWORD) })
        // from other clients
        assertTrue(connects { basicAuth("", FULL_ACCESS_PASSWORD) })
        node.close()
    }

    @Test
    fun `accept requests without an origin`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        assertEquals(HttpStatusCode.OK, createInvoice(withCredentials = true).status)
        node.close()
    }
}

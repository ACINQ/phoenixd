package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CrossSiteTestsCommon {

    private suspend fun ApplicationTestBuilder.createInvoice(vararg headers: Pair<String, String>): HttpResponse =
        client.submitForm("/createinvoice", parameters { append("description", "test invoice") }) {
            basicAuth("", FULL_ACCESS_PASSWORD)
            headers.forEach { (name, value) -> header(name, value) }
        }

    @Test
    fun `reject cross-site requests from browsers`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // a form posted by another web site, with credentials cached by the browser
        assertEquals(HttpStatusCode.Forbidden, createInvoice("Sec-Fetch-Site" to "cross-site").status)
        assertEquals(HttpStatusCode.Forbidden, createInvoice("Sec-Fetch-Site" to "same-site").status)
        // older browsers only send an origin
        assertEquals(HttpStatusCode.Forbidden, createInvoice(HttpHeaders.Origin to "https://evil.com").status)
        assertEquals(HttpStatusCode.Forbidden, createInvoice(HttpHeaders.Origin to "http://localhost:3000").status)
        assertEquals(HttpStatusCode.Forbidden, createInvoice(HttpHeaders.Origin to "null").status)
        node.close()
    }

    @Test
    fun `cross-site websockets must provide the password explicitly`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // with credentials cached by the browser
        val response = client.get("/websocket") {
            basicAuth("", FULL_ACCESS_PASSWORD)
            header("Sec-Fetch-Site", "cross-site")
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
        // without cached credentials, the request is not rejected as cross-site (it then fails, since it isn't a real
        // websocket handshake and the password is wrong)
        val response2 = client.get("/websocket") {
            header("Sec-Fetch-Site", "cross-site")
            header(HttpHeaders.SecWebSocketProtocol, "wrong-password")
        }
        assertNotEquals(HttpStatusCode.Forbidden, response2.status)
        node.close()
    }

    @Test
    fun `accept other requests`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // clients that are not browsers
        assertEquals(HttpStatusCode.OK, createInvoice().status)
        // same-origin requests, and requests typed by the user in the address bar
        assertEquals(HttpStatusCode.OK, createInvoice("Sec-Fetch-Site" to "same-origin").status)
        assertEquals(HttpStatusCode.OK, createInvoice("Sec-Fetch-Site" to "none").status)
        assertEquals(HttpStatusCode.OK, createInvoice(HttpHeaders.Origin to "http://localhost", HttpHeaders.Host to "localhost").status)
        assertEquals(HttpStatusCode.OK, createInvoice(HttpHeaders.Origin to "https://phoenixd.example.com", HttpHeaders.Host to "phoenixd.example.com").status)
        node.close()
    }
}

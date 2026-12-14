package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import fr.acinq.phoenixd.ApiTestNode.Companion.LIMITED_ACCESS_PASSWORD
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class AuthenticationTestsCommon {

    @Test
    fun `authenticate with passwords`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        suspend fun status(path: String, password: String) = client.submitForm(path, parameters { append("lnurl", "invalid") }) { basicAuth("", password) }.status
        // decodeoffer accepts both passwords, lnurlauth only the full-access one
        // (the requests themselves are invalid: we only check whether they were authenticated)
        assertNotEquals(HttpStatusCode.Unauthorized, status("/decodeoffer", FULL_ACCESS_PASSWORD))
        assertNotEquals(HttpStatusCode.Unauthorized, status("/decodeoffer", LIMITED_ACCESS_PASSWORD))
        assertEquals(HttpStatusCode.Unauthorized, status("/decodeoffer", FULL_ACCESS_PASSWORD.dropLast(1)))
        assertEquals(HttpStatusCode.Unauthorized, status("/decodeoffer", ""))
        assertNotEquals(HttpStatusCode.Unauthorized, status("/lnurlauth", FULL_ACCESS_PASSWORD))
        assertEquals(HttpStatusCode.Unauthorized, status("/lnurlauth", LIMITED_ACCESS_PASSWORD))
        node.close()
    }
}

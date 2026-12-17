package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import io.ktor.client.plugins.websocket.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Websockets can't be tested on native: ktor's test client doesn't support them there ("Websockets for native are not supported"). */
class BrowserWebsocketTestsJvm {

    @Test
    fun `reject websockets opened from a browser`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        val client = createClient { install(WebSockets) }
        suspend fun connects(block: HttpRequestBuilder.() -> Unit): Boolean = runCatching { client.webSocket("/websocket", request = block) {} }.isSuccess
        // with credentials cached by the browser
        assertFalse(connects { basicAuth("", FULL_ACCESS_PASSWORD); header(HttpHeaders.Origin, "https://evil.com") })
        // from other clients
        assertTrue(connects { basicAuth("", FULL_ACCESS_PASSWORD) })
        node.close()
    }
}

package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.LIMITED_ACCESS_PASSWORD
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.Test
import kotlin.test.assertEquals

class ExportTestsCommon {

    @Test
    fun `export requires full access`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // (we don't call it with full access: that would write a file in the datadir of whoever runs the tests)
        val response = client.post("/export") { basicAuth("", LIMITED_ACCESS_PASSWORD) }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        node.close()
    }
}

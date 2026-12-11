package fr.acinq.phoenixd

import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import fr.acinq.phoenixd.ApiTestNode.Companion.LIMITED_ACCESS_PASSWORD
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class WebhookAllowedHostsTestsCommon {

    private suspend fun ApplicationTestBuilder.createInvoice(password: String, webhookUrl: String): HttpResponse = withTimeout(10.seconds) {
        client.submitForm(
            url = "/createinvoice",
            formParameters = parameters {
                append("description", "test invoice")
                append("webhookUrl", webhookUrl)
            }
        ) { basicAuth("", password) }
    }

    @Test
    fun `limited access can only use allowed webhook hosts`() = testApplication {
        val node = ApiTestNode()
        val api = Api(node.nodeParams, node.peer, MutableSharedFlow(), FULL_ACCESS_PASSWORD, LIMITED_ACCESS_PASSWORD, emptyList(), "webhook-secret", node.loggerFactory, webhookAllowedHosts = listOf("shop.example.com"))
        installApi(api)

        createInvoice(LIMITED_ACCESS_PASSWORD, "http://127.0.0.1:8080/internal").let { response ->
            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertContains(response.bodyAsText(), "--webhook-allowed-host")
        }
        createInvoice(LIMITED_ACCESS_PASSWORD, "https://shop.example.com.evil.com/hook").let { response ->
            assertEquals(HttpStatusCode.BadRequest, response.status)
        }
        createInvoice(LIMITED_ACCESS_PASSWORD, "https://SHOP.example.com/hook").let { response ->
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        }
        // full access is trusted
        createInvoice(FULL_ACCESS_PASSWORD, "http://127.0.0.1:8080/internal").let { response ->
            assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        }
        node.close()
    }

    @Test
    fun `limited access cannot set webhooks without allowed hosts`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        createInvoice(LIMITED_ACCESS_PASSWORD, "https://shop.example.com/hook").let { response ->
            assertEquals(HttpStatusCode.BadRequest, response.status)
        }
        node.close()
    }
}

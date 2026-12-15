package fr.acinq.phoenixd

import fr.acinq.bitcoin.Chain
import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import fr.acinq.phoenixd.conf.LSP
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class SendAllTestsCommon {

    private suspend fun ApplicationTestBuilder.payAmountlessOffer(vararg params: Pair<String, String>): HttpResponse {
        val offer = ApiTestNode.nodeParams(Chain.Testnet3).defaultOffer(LSP.from(Chain.Testnet3).walletParams.trampolineNode.id).offer
        return withTimeout(10.seconds) {
            client.submitForm(
                url = "/payoffer",
                formParameters = parameters {
                    append("offer", offer.encode())
                    params.forEach { (k, v) -> append(k, v) }
                }
            ) { basicAuth("", FULL_ACCESS_PASSWORD) }
        }
    }

    @Test
    fun `sendAll=false does not send all`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // the offer has no amount: without sendAll, an amount must be provided
        val response = payAmountlessOffer("sendAll" to "false")
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "amountSat")
        // sendAll=false is compatible with an explicit amount: the request goes past amount parsing, and then fails
        // because the offer is for another chain, which lightning-kmp checks before anything is paid
        val mainnetOffer = ApiTestNode.nodeParams(Chain.Mainnet).defaultOffer(LSP.from(Chain.Mainnet).walletParams.trampolineNode.id).offer
        val response2 = withTimeout(10.seconds) {
            client.submitForm(
                url = "/payoffer",
                formParameters = parameters {
                    append("offer", mainnetOffer.encode())
                    append("amountSat", "1000")
                    append("sendAll", "false")
                }
            ) { basicAuth("", FULL_ACCESS_PASSWORD) }
        }
        assertEquals(HttpStatusCode.OK, response2.status)
        assertContains(response2.bodyAsText(), "offer is not valid on our chain")
        node.close()
    }

    @Test
    fun `reject invalid sendAll values`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        listOf("", "0", "1", "yes").forEach { value ->
            val response = payAmountlessOffer("sendAll" to value)
            assertEquals(HttpStatusCode.BadRequest, response.status, "sendAll=$value")
            assertContains(response.bodyAsText(), "sendAll")
        }
        node.close()
    }

    @Test
    fun `reject sendAll=true with an amount`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        val response = payAmountlessOffer("sendAll" to "true", "amountSat" to "1000")
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "Cannot use both")
        node.close()
    }
}

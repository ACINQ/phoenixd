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

class ApiTestsCommon {

    @Test
    fun `fail to pay offers for another chain`() = testApplication {
        val node = ApiTestNode(Chain.Testnet3)
        installApi(node.api())

        // offers without an explicit chain are for mainnet
        val mainnetOffer = ApiTestNode.nodeParams(Chain.Mainnet).defaultOffer(LSP.from(Chain.Mainnet).walletParams.trampolineNode.id).offer
        suspend fun payOffer(): HttpResponse = withTimeout(10.seconds) {
            client.submitForm(url = "/payoffer", formParameters = parameters {
                append("offer", mainnetOffer.encode())
                append("amountSat", "1000")
            }) { basicAuth("", FULL_ACCESS_PASSWORD) }
        }
        // the payment fails, and the peer keeps processing requests
        repeat(2) {
            val response = payOffer()
            assertEquals(HttpStatusCode.OK, response.status)
            assertContains(response.bodyAsText(), "offer is not valid on our chain")
        }

        // offers for another chain can still be decoded
        val decoded = client.submitForm(url = "/decodeoffer", formParameters = parameters { append("offer", mainnetOffer.encode()) }) { basicAuth("", FULL_ACCESS_PASSWORD) }
        assertEquals(HttpStatusCode.OK, decoded.status)

        node.close()
    }
}

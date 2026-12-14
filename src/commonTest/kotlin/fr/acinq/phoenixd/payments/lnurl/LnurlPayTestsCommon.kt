package fr.acinq.phoenixd.payments.lnurl

import fr.acinq.lightning.utils.msat
import fr.acinq.phoenixd.ApiTestNode
import fr.acinq.phoenixd.ApiTestNode.Companion.FULL_ACCESS_PASSWORD
import fr.acinq.phoenixd.installApi
import fr.acinq.phoenixd.payments.lnurl.models.LnurlPay
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.assertContains
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LnurlPayTestsCommon {

    private fun payParameters(min: Long, max: Long) = LnurlPay.PaymentParameters(
        initialUrl = Url("https://lnurl.example.com"),
        callback = Url("https://lnurl.example.com/callback"),
        minSendable = min.msat,
        maxSendable = max.msat,
        metadata = LnurlPay.PaymentParameters.Metadata("[]", "description", null, null, null, null, null, null),
        maxCommentLength = null
    )

    @Test
    fun `amount must be in the range accepted by the service`() {
        val params = payParameters(min = 1_000, max = 5_000)
        assertEquals(1_000.msat, params.validateAmount(1_000.msat))
        assertEquals(5_000.msat, params.validateAmount(5_000.msat))
        assertFailsWith<IllegalArgumentException> { params.validateAmount(999.msat) }
        assertFailsWith<IllegalArgumentException> { params.validateAmount(5_001.msat) }
    }

    @Test
    fun `the amount is required`() = testApplication {
        val node = ApiTestNode()
        installApi(node.api())
        // even for a service that accepts a single amount: the user can't check it before paying
        val response = client.submitForm("/lnurlpay", parameters { append("lnurl", "lnurlp://lnurl.invalid/pay") }) { basicAuth("", FULL_ACCESS_PASSWORD) }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "amountSat")
        node.close()
    }
}

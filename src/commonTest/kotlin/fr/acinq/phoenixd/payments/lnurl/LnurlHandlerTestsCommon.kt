package fr.acinq.phoenixd.payments.lnurl

import co.touchlab.kermit.Severity
import co.touchlab.kermit.StaticConfig
import fr.acinq.bitcoin.Chain
import fr.acinq.lightning.crypto.LocalKeyManager
import fr.acinq.lightning.logging.LoggerFactory
import fr.acinq.phoenixd.ApiTestNode
import fr.acinq.phoenixd.payments.lnurl.models.LnurlError
import fr.acinq.phoenixd.payments.lnurl.models.LnurlWithdraw
import io.ktor.http.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class LnurlHandlerTestsCommon {

    private val loggerFactory = LoggerFactory(StaticConfig(minSeverity = Severity.Warn))

    private fun withdrawResponse(description: String) =
        """{"tag":"withdrawRequest","callback":"https://lnurl.example.com/withdraw","k1":"k1","minWithdrawable":1000,"maxWithdrawable":1000,"defaultDescription":"$description"}"""

    @Test
    fun `reject responses that are too large`() = runBlocking {
        val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
            routing {
                get("/small") { call.respondText(withdrawResponse("withdraw"), ContentType.Application.Json) }
                // a valid lnurl response, but way too large: it must not be loaded in memory
                get("/large") { call.respondText(withdrawResponse("a".repeat(5_000_000)), ContentType.Application.Json) }
            }
        }.startSuspend(wait = false)
        val baseUrl = "http://127.0.0.1:${server.engine.resolvedConnectors().first().port}"
        val handler = LnurlHandler(loggerFactory, ApiTestNode.nodeParams(Chain.Testnet3).keyManager as LocalKeyManager)

        assertIs<LnurlWithdraw>(handler.executeLnurl(Url("$baseUrl/small")))
        assertFailsWith<LnurlError.RemoteFailure.TooLarge> { handler.executeLnurl(Url("$baseUrl/large")) }

        server.stopSuspend()
    }
}

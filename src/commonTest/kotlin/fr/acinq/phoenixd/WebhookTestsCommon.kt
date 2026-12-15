package fr.acinq.phoenixd

import fr.acinq.lightning.Lightning.randomBytes32
import fr.acinq.lightning.utils.sat
import fr.acinq.phoenixd.json.ApiType
import io.ktor.http.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class WebhookTestsCommon {

    @Test
    fun `unresponsive webhooks do not block events`() = testApplication {
        // a webhook endpoint that accepts connections but never responds
        val hook = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
            routing { post("/hook") { awaitCancellation() } }
        }.startSuspend(wait = false)
        val hookUrl = Url("http://127.0.0.1:${hook.engine.resolvedConnectors().first().port}/hook")

        val node = ApiTestNode()
        // like in phoenixd, emitting suspends until every subscriber has received the event
        val eventsFlow = MutableSharedFlow<ApiType.ApiEvent>()
        installApi(node.api(eventsFlow = eventsFlow, webhookUrls = listOf(hookUrl)))
        startApplication()
        // the general webhook and the per-invoice webhooks are subscribed
        withTimeout(10.seconds) { eventsFlow.subscriptionCount.first { it >= 2 } }

        // phoenixd's events flow comes from lightning-kmp's node events: emitting must never block, whatever the webhooks do
        withTimeout(5.seconds) {
            repeat(20) {
                eventsFlow.emit(ApiType.PaymentReceived(1_000.sat, randomBytes32(), externalId = null, payerNote = null, payerKey = null, webhookUrl = hookUrl))
            }
        }

        hook.stopSuspend()
        node.close()
    }
}

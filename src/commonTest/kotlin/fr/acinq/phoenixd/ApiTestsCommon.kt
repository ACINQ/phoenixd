package fr.acinq.phoenixd

import co.touchlab.kermit.Severity
import co.touchlab.kermit.StaticConfig
import fr.acinq.bitcoin.Chain
import fr.acinq.lightning.Lightning.randomBytes
import fr.acinq.lightning.NodeParams
import fr.acinq.lightning.blockchain.electrum.ElectrumClient
import fr.acinq.lightning.blockchain.electrum.ElectrumWatcher
import fr.acinq.lightning.crypto.LocalKeyManager
import fr.acinq.lightning.db.ChannelsDb
import fr.acinq.lightning.db.Databases
import fr.acinq.lightning.db.PaymentsDb
import fr.acinq.lightning.io.Peer
import fr.acinq.lightning.io.TcpSocket
import fr.acinq.lightning.logging.LoggerFactory
import fr.acinq.lightning.utils.toByteVector
import fr.acinq.phoenixd.conf.LSP
import fr.acinq.phoenixd.db.SqliteChannelsDb
import fr.acinq.phoenixd.db.SqlitePaymentsDb
import fr.acinq.phoenixd.db.createPhoenixDb
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class ApiTestsCommon {

    private val loggerFactory = LoggerFactory(StaticConfig(minSeverity = Severity.Warn))

    private fun nodeParams(chain: Chain): NodeParams {
        val keyManager = LocalKeyManager(randomBytes(64).toByteVector(), chain, LSP.from(chain).swapInXpub)
        return NodeParams(chain, loggerFactory, keyManager)
    }

    @Test
    fun `reject offers for another chain`() = testApplication {
        val chain = Chain.Testnet3
        val nodeParams = nodeParams(chain)
        val walletParams = LSP.from(chain).walletParams
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val testdir = Path(SystemTemporaryDirectory, "phoenix_tests", "phoenix_api_${randomBytes(8).toByteVector().toHex()}")
        SystemFileSystem.createDirectories(testdir)
        val driver = createAppDbDriver(testdir, chain, nodeParams.nodeId)
        val database = createPhoenixDb(driver)
        val electrumClient = ElectrumClient(scope, loggerFactory)
        // the peer is never connected, but its event loop runs: this is what an offer for another chain used to crash
        val peer = Peer(
            nodeParams = nodeParams,
            walletParams = walletParams,
            client = electrumClient,
            watcher = ElectrumWatcher(electrumClient, scope, loggerFactory),
            db = object : Databases {
                override val channels: ChannelsDb = SqliteChannelsDb(driver, database)
                override val payments: PaymentsDb = SqlitePaymentsDb(database)
            },
            socketBuilder = TcpSocket.Builder(),
            scope = scope
        )
        val api = Api(nodeParams, peer, MutableSharedFlow(), "full-access-password", "limited-access-password", emptyList(), "webhook-secret", loggerFactory)
        application { with(api) { module() } }

        // offers without an explicit chain are for mainnet
        val mainnetOffer = nodeParams(Chain.Mainnet).defaultOffer(LSP.from(Chain.Mainnet).walletParams.trampolineNode.id).offer
        val response = withTimeout(10.seconds) {
            client.submitForm(
                url = "/payoffer",
                formParameters = parameters {
                    append("offer", mainnetOffer.encode())
                    append("amountSat", "1000")
                }
            ) { basicAuth("", "full-access-password") }
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "offer is not valid on testnet")

        scope.cancel()
        driver.close()
    }
}

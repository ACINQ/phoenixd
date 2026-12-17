package fr.acinq.phoenixd

import app.cash.sqldelight.db.SqlDriver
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
import fr.acinq.phoenixd.json.ApiType
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory

/** A node that is never connected, but whose peer event loop runs, to test the http api. */
class ApiTestNode(val chain: Chain = Chain.Testnet3) {
    val loggerFactory = LoggerFactory(StaticConfig(minSeverity = Severity.Warn))
    val nodeParams = nodeParams(chain, loggerFactory)
    val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val driver: SqlDriver = run {
        val testdir = Path(SystemTemporaryDirectory, "phoenix_tests", "phoenix_api_${randomBytes(8).toByteVector().toHex()}")
        SystemFileSystem.createDirectories(testdir)
        createAppDbDriver(testdir, chain, nodeParams.nodeId)
    }
    private val database = createPhoenixDb(driver)
    val peer = ElectrumClient(scope, loggerFactory).let { electrumClient ->
        Peer(
            nodeParams = nodeParams,
            walletParams = LSP.from(chain).walletParams,
            client = electrumClient,
            watcher = ElectrumWatcher(electrumClient, scope, loggerFactory),
            db = object : Databases {
                override val channels: ChannelsDb = SqliteChannelsDb(driver, database)
                override val payments: PaymentsDb = SqlitePaymentsDb(database)
            },
            socketBuilder = TcpSocket.Builder(),
            scope = scope
        )
    }

    fun api(
        eventsFlow: MutableSharedFlow<ApiType.ApiEvent> = MutableSharedFlow(),
        webhookUrls: List<Url> = emptyList(),
    ): Api = Api(nodeParams, peer, eventsFlow, FULL_ACCESS_PASSWORD, LIMITED_ACCESS_PASSWORD, webhookUrls, "webhook-secret", loggerFactory)

    /** The peer's coroutines must be stopped before the database is closed: they may still be using it. */
    suspend fun close() {
        scope.coroutineContext.job.cancelAndJoin()
        driver.close()
    }

    companion object {
        const val FULL_ACCESS_PASSWORD = "full-access-password"
        const val LIMITED_ACCESS_PASSWORD = "limited-access-password"

        fun nodeParams(chain: Chain, loggerFactory: LoggerFactory = LoggerFactory(StaticConfig(minSeverity = Severity.Warn))): NodeParams {
            val keyManager = LocalKeyManager(randomBytes(64).toByteVector(), chain, LSP.from(chain).swapInXpub)
            return NodeParams(chain, loggerFactory, keyManager)
        }
    }
}

fun ApplicationTestBuilder.installApi(api: Api) {
    application { with(api) { module() } }
}

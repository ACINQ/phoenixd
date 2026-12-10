package fr.acinq.phoenixd.conf

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.context
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.transformAll
import com.github.ajalt.clikt.testing.test
import fr.acinq.lightning.Lightning.randomBytes32
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ConfFileTestsCommon {

    private class TestCommand(confFile: Path) : CliktCommand() {
        val password by option("--http-password").transformAll { values -> rejectEmptySecret(values.lastOrNull()) }

        init {
            context { valueSource = ListValueSource.fromFile(confFile) }
        }

        override fun run() {}
    }

    private fun tempFile(content: String): Path {
        val path = Path(SystemTemporaryDirectory, "phoenixd-conf-${randomBytes32().toHex().take(16)}")
        SystemFileSystem.sink(path).buffered().use { it.writeString(content) }
        return path
    }

    @Test
    fun `read conf file`() {
        val path = tempFile("chain=testnet\nhttp-password=s3cr3t\n")
        assertEquals(listOf("chain" to "testnet", "http-password" to "s3cr3t"), readConfFile(path))
    }

    @Test
    fun `keep values containing an equal sign`() {
        // base64 secrets end with '=' padding, and may not be truncated or emptied
        val path = tempFile("http-password=c2VjcmV0IHBhc3N3b3Jk==\nwebhook-secret=a=b=c\n")
        assertEquals(listOf("http-password" to "c2VjcmV0IHBhc3N3b3Jk==", "webhook-secret" to "a=b=c"), readConfFile(path))
    }

    @Test
    fun `ignore lines without an equal sign`() {
        val path = tempFile("\nhttp-password\nchain=testnet\n")
        assertEquals(listOf("chain" to "testnet"), readConfFile(path))
    }

    @Test
    fun `read base64 password`() {
        val cmd = TestCommand(tempFile("http-password=c2VjcmV0IHBhc3N3b3Jk=\n"))
        val result = cmd.test("")
        assertEquals(0, result.statusCode, result.output)
        assertEquals("c2VjcmV0IHBhc3N3b3Jk=", cmd.password)
    }

    @Test
    fun `reject empty password`() {
        val result = TestCommand(tempFile("http-password=\n")).test("")
        assertNotEquals(0, result.statusCode)
        assertContains(result.stderr, "must not be empty")
    }

    @Test
    fun `reject empty password on the command line`() {
        val result = TestCommand(tempFile("")).test(listOf("--http-password="))
        assertNotEquals(0, result.statusCode)
        assertContains(result.stderr, "must not be empty")
    }

    @Test
    fun `password not provided`() {
        val cmd = TestCommand(tempFile(""))
        val result = cmd.test("")
        assertEquals(0, result.statusCode, result.output)
        assertEquals(null, cmd.password)
    }
}

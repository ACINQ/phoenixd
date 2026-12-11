package fr.acinq.phoenixd.conf

import fr.acinq.lightning.Lightning.randomBytes32
import fr.acinq.phoenixd.Phoenixd
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On the jvm, the umask is only set by the start script: these tests run with the default umask of the test runner. */
class FilePermissionsTestsJvm {

    private fun tempPath(name: String): Path = Path(SystemTemporaryDirectory, "phoenix_tests", "$name-${randomBytes32().toHex().take(16)}")

    private fun permissions(path: Path): String = PosixFilePermissions.toString(Files.getPosixFilePermissions(java.nio.file.Path.of(path.toString())))

    @Test
    fun `create a private datadir`() {
        val datadir = tempPath("datadir")
        restrictFilePermissions(datadir)
        assertTrue(Files.isDirectory(java.nio.file.Path.of(datadir.toString())))
        assertEquals("rwx------", permissions(datadir))
    }

    @Test
    fun `create a private seed file`() {
        // e.g. with --seed-path, outside the datadir
        val seedPath = tempPath("seed")
        SystemFileSystem.createDirectories(seedPath.parent!!)
        val seed = Phoenixd.SeedSpec.SeedPath(seedPath).getOrGenerateSeed()
        assertTrue(seed.isNew)
        assertEquals("rw-------", permissions(seedPath))
    }
}

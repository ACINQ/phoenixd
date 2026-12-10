package fr.acinq.phoenixd.conf

import com.github.ajalt.clikt.parameters.options.OptionTransformContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readLine

/**
 * Reads `key=value` lines. Only the first `=` separates the key from the value, since values may contain `=` (e.g.
 * base64 secrets end with `=` padding). Lines without `=` are ignored.
 */
fun readConfFile(confFile: Path): List<Pair<String, String>> =
    buildList {
        if (SystemFileSystem.exists(confFile)) {
            SystemFileSystem.source(confFile).buffered().use {
                while (true) {
                    val line = it.readLine() ?: break
                    val parts = line.split("=", limit = 2)
                    if (parts.size == 2) add(parts[0] to parts[1])
                }
            }
        }
    }

/** Rejects an empty secret: an empty http password would let anyone authenticate, an empty webhook secret would let anyone sign webhooks. */
fun OptionTransformContext.rejectEmptySecret(value: String?): String? =
    value?.also { if (it.isBlank()) fail("must not be empty") }

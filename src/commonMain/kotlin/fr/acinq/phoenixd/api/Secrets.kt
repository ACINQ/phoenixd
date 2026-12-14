package fr.acinq.phoenixd.api

/**
 * Compares a secret provided by a client with the [expected] one, in a time that doesn't depend on how many of their
 * characters match: a regular comparison returns at the first difference, which lets an attacker guess the secret one
 * character at a time by timing responses.
 */
fun secretEquals(provided: String, expected: String): Boolean {
    val p = provided.encodeToByteArray()
    val e = expected.encodeToByteArray()
    var diff = p.size xor e.size
    for (i in e.indices) {
        diff = diff or (e[i].toInt() xor (if (i < p.size) p[i].toInt() else 0))
    }
    return diff == 0
}

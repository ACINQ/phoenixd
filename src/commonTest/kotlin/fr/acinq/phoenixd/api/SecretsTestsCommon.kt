package fr.acinq.phoenixd.api

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecretsTestsCommon {

    @Test
    fun `compare secrets`() {
        assertTrue(secretEquals("s3cr3t", "s3cr3t"))
        assertTrue(secretEquals("pässwörd", "pässwörd"))
        assertFalse(secretEquals("s3cr3T", "s3cr3t"))
        assertFalse(secretEquals("s3cr3", "s3cr3t"))
        assertFalse(secretEquals("s3cr3tt", "s3cr3t"))
        assertFalse(secretEquals("", "s3cr3t"))
        assertFalse(secretEquals("s3cr3t", ""))
        // a prefix padded with zero bytes must not match
        assertFalse(secretEquals("s3cr3t", "s3cr3t\u0000"))
        assertFalse(secretEquals("s3cr3t\u0000", "s3cr3t"))
    }
}

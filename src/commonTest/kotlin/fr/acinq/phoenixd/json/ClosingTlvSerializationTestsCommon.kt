package fr.acinq.phoenixd.json

import fr.acinq.bitcoin.ByteVector
import fr.acinq.bitcoin.ByteVector32
import fr.acinq.bitcoin.ByteVector64
import fr.acinq.bitcoin.crypto.musig2.IndividualNonce
import fr.acinq.lightning.json.JsonSerializers
import fr.acinq.lightning.utils.sat
import fr.acinq.lightning.wire.ClosingComplete
import fr.acinq.lightning.wire.ClosingCompleteTlv
import fr.acinq.lightning.wire.ClosingSig
import fr.acinq.lightning.wire.ClosingSigTlv
import fr.acinq.lightning.wire.TlvStream
import kotlin.test.Test
import kotlin.test.assertContains

class ClosingTlvSerializationTestsCommon {

    @Test
    fun `serialize closing messages stored while a channel is negotiating`() {
        // These are the TLV records a non-taproot mutual close puts on Negotiating.localClosingComplete
        // (and on closing_sig). lightning-kmp's JSON module does not register them, so listchannels throws.
        val sig = ByteVector64("ab".repeat(64))
        val script = ByteVector("0014" + "11".repeat(20))
        val channelId = ByteVector32("22".repeat(32))
        val closingComplete = ClosingComplete(
            channelId = channelId,
            closerScriptPubKey = script,
            closeeScriptPubKey = script,
            fees = 250.sat,
            lockTime = 800_000,
            tlvStream = TlvStream(
                ClosingCompleteTlv.CloserAndCloseeOutputs(sig),
                ClosingCompleteTlv.CloserOutputOnly(sig),
                ClosingCompleteTlv.CloseeOutputOnly(sig),
            )
        )
        val completeJson = ApiJson.json.encodeToString(JsonSerializers.ClosingCompleteSerializer, closingComplete)
        assertContains(completeJson, ClosingCompleteTlv.CloserAndCloseeOutputs::class.qualifiedName!!)
        assertContains(completeJson, ClosingCompleteTlv.CloserOutputOnly::class.qualifiedName!!)
        assertContains(completeJson, ClosingCompleteTlv.CloseeOutputOnly::class.qualifiedName!!)
        assertContains(completeJson, sig.toString())

        val partial = ByteVector32("cd".repeat(32))
        val closingSig = ClosingSig(
            channelId = channelId,
            closerScriptPubKey = script,
            closeeScriptPubKey = script,
            fees = 250.sat,
            lockTime = 800_000,
            tlvStream = TlvStream(
                ClosingSigTlv.CloserAndCloseeOutputs(sig),
                ClosingSigTlv.CloserOutputOnly(sig),
                ClosingSigTlv.CloseeOutputOnly(sig),
                ClosingSigTlv.CloserOutputOnlyPartialSignature(partial),
                ClosingSigTlv.CloseeOutputOnlyPartialSignature(partial),
                ClosingSigTlv.CloserAndCloseeOutputsPartialSignature(partial),
                ClosingSigTlv.NextCloseeNonce(IndividualNonce(ByteArray(66) { 7 })),
            )
        )
        val sigJson = ApiJson.json.encodeToString(JsonSerializers.ClosingSigSerializer, closingSig)
        assertContains(sigJson, ClosingSigTlv.CloserAndCloseeOutputs::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.CloserOutputOnly::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.CloseeOutputOnly::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.CloserOutputOnlyPartialSignature::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.CloseeOutputOnlyPartialSignature::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.CloserAndCloseeOutputsPartialSignature::class.qualifiedName!!)
        assertContains(sigJson, ClosingSigTlv.NextCloseeNonce::class.qualifiedName!!)
        assertContains(sigJson, sig.toString())
    }
}

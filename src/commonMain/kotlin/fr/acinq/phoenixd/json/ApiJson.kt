@file:OptIn(ExperimentalSerializationApi::class)
@file:UseSerializers(
    // Same approach as lightning-kmp: serializers for types we don't own are declared in this file,
    // and @file:UseSerializers lets the compiler plug them into the surrogate classes below.
    JsonSerializers.ByteVector32Serializer::class,
    JsonSerializers.ByteVector64Serializer::class,
    JsonSerializers.IndividualNonceSerializer::class,
)

package fr.acinq.phoenixd.json

import fr.acinq.bitcoin.ByteVector32
import fr.acinq.bitcoin.ByteVector64
import fr.acinq.bitcoin.crypto.musig2.IndividualNonce
import fr.acinq.lightning.json.JsonSerializers
import fr.acinq.lightning.wire.ClosingCompleteTlv
import fr.acinq.lightning.wire.ClosingSigTlv
import fr.acinq.lightning.wire.Tlv
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.plus
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * JSON used by the HTTP API.
 *
 * lightning-kmp registers only the taproot partial-signature variants of [ClosingCompleteTlv].
 * A non-taproot mutual close stores [ClosingCompleteTlv.CloserAndCloseeOutputs] (and the other
 * full signatures) on [fr.acinq.lightning.channel.states.Negotiating.localClosingComplete], and
 * none of the [ClosingSigTlv] subclasses are registered, so `listchannels` cannot encode that state.
 * `@Serializer(forClass = ...)` cannot be generated for classes from another module, so these
 * serializers delegate to surrogates the same way lightning-kmp's [JsonSerializers.SurrogateSerializer] does.
 */
object ApiJson {
    private val closingTlvModule = SerializersModule {
        polymorphic(Tlv::class) {
            subclass(ClosingCompleteTlv.CloserOutputOnly::class, ClosingCompleteTlvCloserOutputOnlySerializer)
            subclass(ClosingCompleteTlv.CloseeOutputOnly::class, ClosingCompleteTlvCloseeOutputOnlySerializer)
            subclass(ClosingCompleteTlv.CloserAndCloseeOutputs::class, ClosingCompleteTlvCloserAndCloseeOutputsSerializer)
            subclass(ClosingSigTlv.CloserOutputOnly::class, ClosingSigTlvCloserOutputOnlySerializer)
            subclass(ClosingSigTlv.CloseeOutputOnly::class, ClosingSigTlvCloseeOutputOnlySerializer)
            subclass(ClosingSigTlv.CloserAndCloseeOutputs::class, ClosingSigTlvCloserAndCloseeOutputsSerializer)
            subclass(ClosingSigTlv.CloserOutputOnlyPartialSignature::class, ClosingSigTlvCloserOutputOnlyPartialSignatureSerializer)
            subclass(ClosingSigTlv.CloseeOutputOnlyPartialSignature::class, ClosingSigTlvCloseeOutputOnlyPartialSignatureSerializer)
            subclass(ClosingSigTlv.CloserAndCloseeOutputsPartialSignature::class, ClosingSigTlvCloserAndCloseeOutputsPartialSignatureSerializer)
            subclass(ClosingSigTlv.NextCloseeNonce::class, ClosingSigTlvNextCloseeNonceSerializer)
        }
    }

    val json = Json {
        prettyPrint = true
        isLenient = true
        explicitNulls = false
        serializersModule = JsonSerializers.json.serializersModule + closingTlvModule
    }
}

@Serializable
private data class SignatureSurrogate(val sig: ByteVector64)

@Serializable
private data class PartialSignatureSurrogate(val psig: ByteVector32)

@Serializable
private data class NonceSurrogate(val nonce: IndividualNonce)

private class NamedSurrogateSerializer<T, S>(
    serialName: String,
    private val transform: (T) -> S,
    private val delegate: KSerializer<S>,
) : KSerializer<T> {
    override val descriptor: SerialDescriptor = SerialDescriptor(serialName, delegate.descriptor)
    override fun serialize(encoder: Encoder, value: T) = delegate.serialize(encoder, transform(value))
    override fun deserialize(decoder: Decoder): T = TODO("json deserialization is not supported")
}

private val ClosingCompleteTlvCloserOutputOnlySerializer =
    signatureSerializer<ClosingCompleteTlv.CloserOutputOnly> { it.sig }

private val ClosingCompleteTlvCloseeOutputOnlySerializer =
    signatureSerializer<ClosingCompleteTlv.CloseeOutputOnly> { it.sig }

private val ClosingCompleteTlvCloserAndCloseeOutputsSerializer =
    signatureSerializer<ClosingCompleteTlv.CloserAndCloseeOutputs> { it.sig }

private val ClosingSigTlvCloserOutputOnlySerializer =
    signatureSerializer<ClosingSigTlv.CloserOutputOnly> { it.sig }

private val ClosingSigTlvCloseeOutputOnlySerializer =
    signatureSerializer<ClosingSigTlv.CloseeOutputOnly> { it.sig }

private val ClosingSigTlvCloserAndCloseeOutputsSerializer =
    signatureSerializer<ClosingSigTlv.CloserAndCloseeOutputs> { it.sig }

private val ClosingSigTlvCloserOutputOnlyPartialSignatureSerializer =
    partialSignatureSerializer<ClosingSigTlv.CloserOutputOnlyPartialSignature> { it.psig }

private val ClosingSigTlvCloseeOutputOnlyPartialSignatureSerializer =
    partialSignatureSerializer<ClosingSigTlv.CloseeOutputOnlyPartialSignature> { it.psig }

private val ClosingSigTlvCloserAndCloseeOutputsPartialSignatureSerializer =
    partialSignatureSerializer<ClosingSigTlv.CloserAndCloseeOutputsPartialSignature> { it.psig }

private val ClosingSigTlvNextCloseeNonceSerializer =
    NamedSurrogateSerializer<ClosingSigTlv.NextCloseeNonce, NonceSurrogate>(
        serialName = ClosingSigTlv.NextCloseeNonce::class.qualifiedName!!,
        transform = { NonceSurrogate(it.nonce) },
        delegate = NonceSurrogate.serializer(),
    )

private inline fun <reified T : Tlv> signatureSerializer(noinline transform: (T) -> ByteVector64): KSerializer<T> =
    NamedSurrogateSerializer<T, SignatureSurrogate>(T::class.qualifiedName!!, { SignatureSurrogate(transform(it)) }, SignatureSurrogate.serializer())

private inline fun <reified T : Tlv> partialSignatureSerializer(noinline transform: (T) -> ByteVector32): KSerializer<T> =
    NamedSurrogateSerializer<T, PartialSignatureSurrogate>(T::class.qualifiedName!!, { PartialSignatureSurrogate(transform(it)) }, PartialSignatureSurrogate.serializer())

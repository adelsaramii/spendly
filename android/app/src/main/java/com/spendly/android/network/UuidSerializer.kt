package com.spendly.android.network

import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Serializer for the `@Contextual java.util.UUID` properties the OpenAPI
 * generator emits for `format: uuid` fields (User.id, Category.id,
 * Expense.id, *.category_id). On the wire a UUID is the canonical
 * 36-character string, which is what the backend sends and expects.
 *
 * Registered in [NetworkModule.provideJson]. We generate models only (no
 * supporting files), so the generator's own adapter is not available.
 */
internal object UuidSerializer : KSerializer<UUID> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("java.util.UUID", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: UUID) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): UUID {
        val raw = decoder.decodeString()
        return try {
            UUID.fromString(raw)
        } catch (e: IllegalArgumentException) {
            // The value is deliberately left out of the message.
            throw SerializationException("Malformed UUID string", e)
        }
    }
}

package com.stremio.lite.data.addon

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer

/**
 * Reads a list and drops the entries that do not parse, as stremio-core does with `VecSkipError`.
 *
 * Addons are written by many people and their responses vary. Failing a whole list over one entry
 * is how a single odd addon once hid every other addon in the account.
 */
class LenientListSerializer<T>(private val element: KSerializer<T>) : KSerializer<List<T>> {
    private val delegate = ListSerializer(element)

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: List<T>) = delegate.serialize(encoder, value)

    override fun deserialize(decoder: Decoder): List<T> {
        val input = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val array = input.decodeJsonElement() as? JsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            runCatching { input.json.decodeFromJsonElement(element, item) }.getOrNull()
        }
    }
}

/** Hints are optional extras: anything that is not an object, such as `[]`, counts as no hints. */
private fun objectOrEmpty(element: JsonElement): JsonElement =
    element as? JsonObject ?: JsonObject(emptyMap())

object LenientBehaviorHints : JsonTransformingSerializer<BehaviorHints>(BehaviorHints.serializer()) {
    override fun transformDeserialize(element: JsonElement) = objectOrEmpty(element)
}

object LenientStreamHints : JsonTransformingSerializer<StreamBehaviorHints>(StreamBehaviorHints.serializer()) {
    override fun transformDeserialize(element: JsonElement) = objectOrEmpty(element)
}

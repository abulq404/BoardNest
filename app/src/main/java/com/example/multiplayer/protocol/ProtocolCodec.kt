package com.example.multiplayer.protocol

import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Safe codec for multiplayer envelopes enforcing the 64 KB cap,
 * version checking, unknown-type resilience, and malformed-JSON safety.
 */
object ProtocolCodec {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = false
    }

    sealed class DecodeResult {
        data class Ok(val envelope: MultiplayerEnvelope) : DecodeResult()
        data class Oversized(val byteLength: Int) : DecodeResult()
        data class Malformed(val reason: String) : DecodeResult()
        data class UnknownType(val rawType: String) : DecodeResult()
        data class VersionMismatch(val remoteVersion: Int, val expectedVersion: Int = PROTOCOL_VERSION) : DecodeResult()
    }

    fun encode(envelope: MultiplayerEnvelope): ByteArray? {
        val text = json.encodeToString(envelope)
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_PAYLOAD_BYTES) return null
        return bytes
    }

    fun decode(bytes: ByteArray): DecodeResult {
        if (bytes.size > MAX_PAYLOAD_BYTES) {
            return DecodeResult.Oversized(bytes.size)
        }
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            return DecodeResult.Malformed("Invalid UTF-8")
        }
        return decodeString(text)
    }

    fun decodeString(raw: String): DecodeResult {
        val byteLen = raw.toByteArray(Charsets.UTF_8).size
        if (byteLen > MAX_PAYLOAD_BYTES) {
            return DecodeResult.Oversized(byteLen)
        }
        val root = try {
            json.parseToJsonElement(raw) as? JsonObject
                ?: return DecodeResult.Malformed("Root must be JSON object")
        } catch (e: SerializationException) {
            return DecodeResult.Malformed(e.message ?: "Malformed JSON")
        } catch (e: IllegalArgumentException) {
            return DecodeResult.Malformed(e.message ?: "Invalid JSON")
        }

        val remoteVersion = root["version"]?.jsonPrimitive?.intOrNull
            ?: return DecodeResult.Malformed("Missing version")
        if (remoteVersion != PROTOCOL_VERSION) {
            return DecodeResult.VersionMismatch(remoteVersion, PROTOCOL_VERSION)
        }

        val rawType = root["type"]?.jsonPrimitive?.content
            ?: return DecodeResult.Malformed("Missing message type")
        val typeExists = MessageType.entries.any { it.name == rawType }
        if (!typeExists) {
            return DecodeResult.UnknownType(rawType)
        }

        return try {
            val env = json.decodeFromString<MultiplayerEnvelope>(raw)
            DecodeResult.Ok(env)
        } catch (e: SerializationException) {
            DecodeResult.Malformed(e.message ?: "Envelope decode failed")
        } catch (e: IllegalArgumentException) {
            DecodeResult.Malformed(e.message ?: "Invalid envelope fields")
        }
    }

    inline fun <reified T> encodePayload(payload: T): String = json.encodeToString(payload)

    inline fun <reified T> decodePayload(payloadJson: String): T? = try {
        json.decodeFromString<T>(payloadJson)
    } catch (_: Exception) {
        null
    }
}

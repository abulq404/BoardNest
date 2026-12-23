package com.example.multiplayer.protocol

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure-Kotlin SHA-256 commit-reveal dice protocol for verifiable Ludo rolls.
 * Flow:
 *  1) Host creates commitment: sha256("hostRoll:hostNonceHex") and sends DICE_COMMIT.
 *  2) Active player sends PLAYER_ACTION(ROLL_REQUEST, clientNonceHex).
 *  3) Host reveals (hostRoll, hostNonceHex, clientNonceHex, finalDieValue) via DICE_REVEAL.
 *  4) Every client locally recomputes both the SHA-256 commitment and combined final die value.
 */
object FairDiceProtocol {
    private val secureRandom = SecureRandom()

    data class PendingCommit(
        val turnSeq: Int,
        val rollIndex: Int,
        val seatIndex: Int,
        val hostRoll: Int,
        val hostNonceHex: String,
        val commitmentHex: String
    )

    data class FairDiceAuditState(
        val verifiedRollsCount: Int = 0,
        val hasIntegrityMismatch: Boolean = false
    )

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.toHexString()
    }

    fun generateNonceHex(byteCount: Int = 16): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.toHexString()
    }

    fun commitValue(hostRoll: Int, hostNonceHex: String): String {
        return sha256Hex("$hostRoll:$hostNonceHex")
    }

    fun createCommit(
        turnSeq: Int,
        rollIndex: Int,
        seatIndex: Int,
        hostRoll: Int = secureRandom.nextInt(6) + 1,
        hostNonceHex: String = generateNonceHex(16)
    ): PendingCommit {
        require(hostRoll in 1..6) { "hostRoll must be in 1..6" }
        val commitmentHex = commitValue(hostRoll, hostNonceHex)
        return PendingCommit(
            turnSeq = turnSeq,
            rollIndex = rollIndex,
            seatIndex = seatIndex,
            hostRoll = hostRoll,
            hostNonceHex = hostNonceHex,
            commitmentHex = commitmentHex
        )
    }

    fun deriveFinalRoll(hostRoll: Int, clientNonceHex: String): Int {
        if (clientNonceHex.isBlank()) return hostRoll.coerceIn(1, 6)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(clientNonceHex.toByteArray(Charsets.UTF_8))
        val mix = (digest[0].toInt() and 0xFF) % 6
        return ((hostRoll - 1 + mix) % 6) + 1
    }

    fun buildReveal(pending: PendingCommit, clientNonceHex: String): DiceRevealPayload {
        val finalValue = deriveFinalRoll(pending.hostRoll, clientNonceHex)
        return DiceRevealPayload(
            turnSeq = pending.turnSeq,
            rollIndex = pending.rollIndex,
            seatIndex = pending.seatIndex,
            hostRoll = pending.hostRoll,
            hostNonceHex = pending.hostNonceHex,
            clientNonceHex = clientNonceHex,
            finalDieValue = finalValue,
            commitmentHex = pending.commitmentHex
        )
    }

    fun verifyReveal(
        expectedCommit: DiceCommitPayload,
        reveal: DiceRevealPayload
    ): Boolean {
        if (expectedCommit.turnSeq != reveal.turnSeq) return false
        if (expectedCommit.rollIndex != reveal.rollIndex) return false
        if (expectedCommit.seatIndex != reveal.seatIndex) return false
        if (expectedCommit.commitmentHex != reveal.commitmentHex) return false
        if (reveal.hostRoll !in 1..6 || reveal.finalDieValue !in 1..6) return false
        if (reveal.hostNonceHex.isBlank()) return false
        val recomputedCommit = commitValue(reveal.hostRoll, reveal.hostNonceHex)
        if (recomputedCommit != expectedCommit.commitmentHex) return false
        val recomputedFinal = deriveFinalRoll(reveal.hostRoll, reveal.clientNonceHex)
        return recomputedFinal == reveal.finalDieValue
    }

    private fun ByteArray.toHexString(): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}

package app.wallettracker.domain

import java.math.BigInteger
import java.security.MessageDigest

/**
 * Checks a Bitcoin mainnet address by its checksum: legacy 1… and 3… (Base58Check),
 * segwit bc1q… (bech32, BIP173) and taproot bc1p… (bech32m, BIP350).
 */
object BtcAddress {

    fun isValid(input: String): Boolean {
        val a = input.trim()
        return if (a.startsWith("bc1", ignoreCase = true)) isSegwit(a) else isBase58(a)
    }

    // ---------------------------------------------------------------- Base58Check

    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    /** Base58 text to bytes (leading '1's are zero bytes), null on a character outside the alphabet. */
    fun base58Decode(s: String): ByteArray? {
        var n = BigInteger.ZERO
        for (ch in s) {
            val d = ALPHABET.indexOf(ch)
            if (d < 0) return null
            n = n.multiply(BigInteger.valueOf(58)).add(BigInteger.valueOf(d.toLong()))
        }
        val body = n.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
        val zeros = s.takeWhile { it == '1' }.length
        return ByteArray(zeros) + if (n.signum() == 0) ByteArray(0) else body
    }

    /** The payload of a Base58Check string (checksum verified and removed), or null. */
    fun base58Check(s: String): ByteArray? {
        val raw = base58Decode(s) ?: return null
        if (raw.size < 5) return null
        val payload = raw.copyOfRange(0, raw.size - 4)
        val sum = sha256(sha256(payload)).copyOfRange(0, 4)
        return if (sum.contentEquals(raw.copyOfRange(raw.size - 4, raw.size))) payload else null
    }

    private fun isBase58(a: String): Boolean {
        val p = base58Check(a) ?: return false
        return p.size == 21 && (p[0] == 0.toByte() || p[0] == 5.toByte()) // P2PKH or P2SH
    }

    private fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

    // ---------------------------------------------------------------- bech32 / bech32m

    private const val CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private const val BECH32 = 1
    private const val BECH32M = 0x2bc830a3

    private fun polymod(values: IntArray): Int {
        val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0 until 5) if ((top shr i) and 1 == 1) chk = chk xor gen[i]
        }
        return chk
    }

    private fun isSegwit(input: String): Boolean {
        if (input != input.lowercase() && input != input.uppercase()) return false // mixed case is invalid
        val a = input.lowercase()
        if (a.length > 90) return false
        val sep = a.lastIndexOf('1')
        if (sep < 1 || a.length - sep - 1 < 6) return false
        val hrp = a.substring(0, sep)
        if (hrp != "bc") return false
        val data = a.substring(sep + 1).map { CHARSET.indexOf(it) }
        if (data.any { it < 0 }) return false
        val expanded = hrp.map { it.code shr 5 } + 0 + hrp.map { it.code and 31 }
        val check = polymod((expanded + data).toIntArray())
        val version = data[0]
        if (version > 16) return false
        if (check != (if (version == 0) BECH32 else BECH32M)) return false
        val program = convertBits(data.subList(1, data.size - 6)) ?: return false
        if (program.size !in 2..40) return false
        return version != 0 || program.size == 20 || program.size == 32
    }

    /** 5-bit groups to bytes; null when the padding is wrong. */
    private fun convertBits(data: List<Int>): ByteArray? {
        var acc = 0
        var bits = 0
        val out = ArrayList<Byte>()
        for (v in data) {
            acc = (acc shl 5) or v
            bits += 5
            while (bits >= 8) {
                bits -= 8
                out += ((acc shr bits) and 0xff).toByte()
            }
        }
        if (bits >= 5 || ((acc shl (8 - bits)) and 0xff) != 0) return null
        return out.toByteArray()
    }
}

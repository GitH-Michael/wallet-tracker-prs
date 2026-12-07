package app.wallettracker.domain

import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * A Bitcoin extended public key (xpub / ypub / zpub, mainnet, account level) and the addresses it gives:
 * xpub → P2PKH (1…), ypub → P2SH-P2WPKH (3…, BIP49), zpub → P2WPKH (bc1q…, BIP84).
 * Public derivation only (BIP32 CKDpub), on the phone: the key itself never leaves it.
 * Other prefixes (testnet, multisig Ypub/Zpub, descriptors such as Taproot's tr(…)) are not accepted.
 */
class BtcXpub private constructor(
    val kind: Kind,
    private val depth: Int,
    private val fingerprint: ByteArray,
    private val childNumber: Int,
    private val chainCode: ByteArray,
    private val pubKey: ByteArray, // 33 bytes, compressed
) {
    enum class Kind(val version: Int) { XPUB(0x0488B21E), YPUB(0x049D7CB2), ZPUB(0x04B24746) }

    /** The non-hardened child [index] (BIP32 CKDpub). */
    fun child(index: Int): BtcXpub {
        require(index >= 0) { "hardened index" }
        val mac = Mac.getInstance("HmacSHA512")
        mac.init(SecretKeySpec(chainCode, "HmacSHA512"))
        val i = mac.doFinal(pubKey + ser32(index))
        val il = BigInteger(1, i.copyOfRange(0, 32))
        require(il < Secp256k1.N) { "invalid child" }
        val point = Secp256k1.add(Secp256k1.mul(Secp256k1.G, il), Secp256k1.decompress(pubKey))
            ?: throw IllegalArgumentException("invalid child")
        return BtcXpub(kind, depth + 1, Hashes.hash160(pubKey).copyOfRange(0, 4), index, i.copyOfRange(32, 64), Secp256k1.compress(point))
    }

    /** The address at chain [chain] (0 receive, 1 change), index [index]: m/chain/index below this key. */
    fun address(chain: Int, index: Int): String = child(chain).child(index).ownAddress()

    /** The addresses of chain [chain], index 0, 1, 2…, derived as they are read. */
    fun addresses(chain: Int): Sequence<String> {
        val branch = child(chain)
        return generateSequence(0) { it + 1 }.map { branch.child(it).ownAddress() }
    }

    private fun ownAddress(): String {
        val h = Hashes.hash160(pubKey)
        return when (kind) {
            Kind.XPUB -> Base58.check(byteArrayOf(0) + h)
            Kind.YPUB -> Base58.check(byteArrayOf(5) + Hashes.hash160(byteArrayOf(0, 0x14) + h))
            Kind.ZPUB -> Bech32.segwit("bc", 0, h)
        }
    }

    /** The key's text in its own prefix. */
    fun serialize(): String =
        Base58.check(ser32(kind.version) + byteArrayOf(depth.toByte()) + fingerprint + ser32(childNumber) + chainCode + pubKey)

    companion object {
        /** The key in [input], or null when it isn't a valid mainnet xpub/ypub/zpub. */
        fun parse(input: String): BtcXpub? {
            val p = BtcAddress.base58Check(input.trim()) ?: return null
            if (p.size != 78) return null
            val version = BigInteger(1, p.copyOfRange(0, 4)).toInt()
            val kind = Kind.entries.firstOrNull { it.version == version } ?: return null
            val key = p.copyOfRange(45, 78)
            if (key[0] != 2.toByte() && key[0] != 3.toByte()) return null
            if (runCatching { Secp256k1.decompress(key) }.isFailure) return null
            return BtcXpub(kind, p[4].toInt() and 0xff, p.copyOfRange(5, 9), BigInteger(1, p.copyOfRange(9, 13)).toInt(), p.copyOfRange(13, 45), key)
        }

        fun isValid(input: String) = parse(input) != null

        private fun ser32(i: Int) = byteArrayOf((i ushr 24).toByte(), (i ushr 16).toByte(), (i ushr 8).toByte(), i.toByte())
    }
}

/** secp256k1 point arithmetic (affine, BigInteger): enough for public derivation. Null is the point at infinity. */
internal object Secp256k1 {
    val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    val G = Pair(
        BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
        BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16),
    )
    private val SEVEN = BigInteger.valueOf(7)

    fun add(a: Pair<BigInteger, BigInteger>?, b: Pair<BigInteger, BigInteger>?): Pair<BigInteger, BigInteger>? {
        if (a == null) return b
        if (b == null) return a
        val l = if (a.first == b.first) {
            if ((a.second + b.second).mod(P).signum() == 0) return null
            a.first.pow(2).multiply(BigInteger.valueOf(3)).multiply(a.second.shiftLeft(1).modInverse(P)).mod(P)
        } else {
            (b.second - a.second).multiply((b.first - a.first).modInverse(P)).mod(P)
        }
        val x = (l.pow(2) - a.first - b.first).mod(P)
        return Pair(x, (l.multiply(a.first - x) - a.second).mod(P))
    }

    fun mul(p: Pair<BigInteger, BigInteger>, k: BigInteger): Pair<BigInteger, BigInteger>? {
        var r: Pair<BigInteger, BigInteger>? = null
        for (i in k.bitLength() - 1 downTo 0) {
            r = add(r, r)
            if (k.testBit(i)) r = add(r, p)
        }
        return r
    }

    fun decompress(key: ByteArray): Pair<BigInteger, BigInteger> {
        require(key.size == 33 && (key[0] == 2.toByte() || key[0] == 3.toByte()))
        val x = BigInteger(1, key.copyOfRange(1, 33))
        require(x < P)
        val rhs = (x.pow(3) + SEVEN).mod(P)
        var y = rhs.modPow((P + BigInteger.ONE).shiftRight(2), P)
        require(y.modPow(BigInteger.valueOf(2), P) == rhs) { "not on the curve" }
        if (y.testBit(0) != (key[0] == 3.toByte())) y = P - y
        return Pair(x, y)
    }

    fun compress(p: Pair<BigInteger, BigInteger>): ByteArray {
        val x = p.first.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it }
        return byteArrayOf(if (p.second.testBit(0)) 3 else 2) + x
    }
}

internal object Hashes {
    fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    fun hash160(b: ByteArray): ByteArray = Ripemd160.digest(sha256(b))
}

internal object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    fun check(payload: ByteArray): String {
        val data = payload + Hashes.sha256(Hashes.sha256(payload)).copyOfRange(0, 4)
        var n = BigInteger(1, data)
        val sb = StringBuilder()
        val b58 = BigInteger.valueOf(58)
        while (n.signum() > 0) {
            val qr = n.divideAndRemainder(b58)
            sb.append(ALPHABET[qr[1].toInt()])
            n = qr[0]
        }
        for (b in data) if (b == 0.toByte()) sb.append('1') else break
        return sb.reverse().toString()
    }
}

internal object Bech32 {
    private const val CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"

    private fun polymod(values: List<Int>): Int {
        val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0 until 5) if ((top shr i) and 1 == 1) chk = chk xor gen[i]
        }
        return chk
    }

    /** A segwit v0 address (bech32, BIP173). */
    fun segwit(hrp: String, version: Int, program: ByteArray): String {
        require(version == 0)
        val data = mutableListOf(version)
        var acc = 0
        var bits = 0
        for (b in program) {
            acc = (acc shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                data += (acc shr bits) and 31
            }
        }
        if (bits > 0) data += (acc shl (5 - bits)) and 31
        val expanded = hrp.map { it.code shr 5 } + 0 + hrp.map { it.code and 31 }
        val mod = polymod(expanded + data + List(6) { 0 }) xor 1
        val checksum = (0 until 6).map { (mod shr (5 * (5 - it))) and 31 }
        return hrp + "1" + (data + checksum).joinToString("") { CHARSET[it].toString() }
    }
}

/** RIPEMD-160 (not in the JDK everywhere). */
internal object Ripemd160 {
    private val RL = intArrayOf(
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 7, 4, 13, 1, 10, 6, 15, 3, 12, 0, 9, 5, 2, 14, 11, 8,
        3, 10, 14, 4, 9, 15, 8, 1, 2, 7, 0, 6, 13, 11, 5, 12, 1, 9, 11, 10, 0, 8, 12, 4, 13, 3, 7, 15, 14, 5, 6, 2,
        4, 0, 5, 9, 7, 12, 2, 10, 14, 1, 3, 8, 11, 6, 15, 13,
    )
    private val RR = intArrayOf(
        5, 14, 7, 0, 9, 2, 11, 4, 13, 6, 15, 8, 1, 10, 3, 12, 6, 11, 3, 7, 0, 13, 5, 10, 14, 15, 8, 12, 4, 9, 1, 2,
        15, 5, 1, 3, 7, 14, 6, 9, 11, 8, 12, 2, 10, 0, 4, 13, 8, 6, 4, 1, 3, 11, 15, 0, 5, 12, 2, 13, 9, 7, 10, 14,
        12, 15, 10, 4, 1, 5, 8, 7, 6, 2, 13, 14, 0, 3, 9, 11,
    )
    private val SL = intArrayOf(
        11, 14, 15, 12, 5, 8, 7, 9, 11, 13, 14, 15, 6, 7, 9, 8, 7, 6, 8, 13, 11, 9, 7, 15, 7, 12, 15, 9, 11, 7, 13, 12,
        11, 13, 6, 7, 14, 9, 13, 15, 14, 8, 13, 6, 5, 12, 7, 5, 11, 12, 14, 15, 14, 15, 9, 8, 9, 14, 5, 6, 8, 6, 5, 12,
        9, 15, 5, 11, 6, 8, 13, 12, 5, 12, 13, 14, 11, 8, 5, 6,
    )
    private val SR = intArrayOf(
        8, 9, 9, 11, 13, 15, 15, 5, 7, 7, 8, 11, 14, 14, 12, 6, 9, 13, 15, 7, 12, 8, 9, 11, 7, 7, 12, 7, 6, 15, 13, 11,
        9, 7, 15, 11, 8, 6, 6, 14, 12, 13, 5, 14, 13, 13, 7, 5, 15, 5, 8, 11, 14, 14, 6, 14, 6, 9, 12, 9, 12, 5, 15, 8,
        8, 5, 12, 9, 12, 5, 14, 6, 8, 13, 6, 5, 15, 13, 11, 11,
    )
    private val KL = intArrayOf(0x00000000, 0x5A827999, 0x6ED9EBA1, 0x8F1BBCDC.toInt(), 0xA953FD4E.toInt())
    private val KR = intArrayOf(0x50A28BE6, 0x5C4DD124, 0x6D703EF3, 0x7A6D76E9, 0x00000000)

    private fun f(j: Int, x: Int, y: Int, z: Int): Int = when (j / 16) {
        0 -> x xor y xor z
        1 -> (x and y) or (x.inv() and z)
        2 -> (x or y.inv()) xor z
        3 -> (x and z) or (y and z.inv())
        else -> x xor (y or z.inv())
    }

    fun digest(msg: ByteArray): ByteArray {
        val bitLen = msg.size.toLong() * 8
        val padLen = ((56 - (msg.size + 1) % 64) + 64) % 64
        val m = msg + byteArrayOf(0x80.toByte()) + ByteArray(padLen) + ByteArray(8) { (bitLen ushr (8 * it)).toByte() }
        val h = intArrayOf(0x67452301, 0xEFCDAB89.toInt(), 0x98BADCFE.toInt(), 0x10325476, 0xC3D2E1F0.toInt())
        val x = IntArray(16)
        for (block in 0 until m.size / 64) {
            for (i in 0 until 16) {
                val o = block * 64 + i * 4
                x[i] = (m[o].toInt() and 0xff) or ((m[o + 1].toInt() and 0xff) shl 8) or
                    ((m[o + 2].toInt() and 0xff) shl 16) or ((m[o + 3].toInt() and 0xff) shl 24)
            }
            var al = h[0]; var bl = h[1]; var cl = h[2]; var dl = h[3]; var el = h[4]
            var ar = h[0]; var br = h[1]; var cr = h[2]; var dr = h[3]; var er = h[4]
            for (j in 0 until 80) {
                var t = Integer.rotateLeft(al + f(j, bl, cl, dl) + x[RL[j]] + KL[j / 16], SL[j]) + el
                al = el; el = dl; dl = Integer.rotateLeft(cl, 10); cl = bl; bl = t
                t = Integer.rotateLeft(ar + f(79 - j, br, cr, dr) + x[RR[j]] + KR[j / 16], SR[j]) + er
                ar = er; er = dr; dr = Integer.rotateLeft(cr, 10); cr = br; br = t
            }
            val t = h[1] + cl + dr
            h[1] = h[2] + dl + er
            h[2] = h[3] + el + ar
            h[3] = h[4] + al + br
            h[4] = h[0] + bl + cr
            h[0] = t
        }
        return ByteArray(20) { (h[it / 4] ushr (8 * (it % 4))).toByte() }
    }
}

package app.wallettracker.domain

/** A Solana address: a 32-byte public key in Base58 (32 to 44 characters, no checksum). */
object SolAddress {
    fun isValid(input: String): Boolean {
        val a = input.trim()
        if (a.length !in 32..44) return false
        return BtcAddress.base58Decode(a)?.size == 32
    }
}

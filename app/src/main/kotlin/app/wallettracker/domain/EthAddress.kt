package app.wallettracker.domain

/** An Ethereum address: 0x and 40 hex digits, any case (the EIP-55 checksum isn't checked). */
object EthAddress {
    private val shape = Regex("0[xX][0-9a-fA-F]{40}")

    fun isValid(input: String): Boolean = shape.matches(input.trim())
}

package app.wallettracker

import app.wallettracker.domain.BtcAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bitcoin address checks (ticket #14): Base58Check, BIP173 bech32 and BIP350 bech32m vectors. */
class BtcAddressTest {
    @Test
    fun validAddresses() {
        listOf(
            "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa", // genesis, P2PKH
            "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy", // P2SH
            "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", // BIP173 P2WPKH
            "BC1QW508D6QEJXTDG4Y5R3ZARVARY0C5XW7KV8F3T4", // all upper case is allowed
            "bc1qrp33g0q5c5txsp9arysrx4k6zdkfs4nce4xj0gdcccefvpysxf3qccfmv3", // P2WSH
            "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0", // BIP350 taproot
            "  1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa ", // pasted with spaces
        ).forEach { assertTrue(it, BtcAddress.isValid(it)) }
    }

    @Test
    fun invalidAddresses() {
        listOf(
            "",
            "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNb", // checksum
            "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfN0", // 0 is not Base58
            "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t5", // checksum
            "tb1qw508d6qejxtdg4y5r3zarvary0c5xw7kxpjzsx", // testnet
            "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kemeawh", // v0 with a bech32m checksum (BIP350)
            "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqh2y7hd", // v1 with a bech32 checksum (BIP350)
            "bc1qW508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", // mixed case
            "mipcBbFg9gMiCh81Kj8tqqdgoZub1ZJRfn", // testnet P2PKH
            "0x742d35Cc6634C0532925a3b844Bc454e4438f44e", // an Ethereum address
        ).forEach { assertFalse(it, BtcAddress.isValid(it)) }
    }
}

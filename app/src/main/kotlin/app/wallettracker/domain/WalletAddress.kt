package app.wallettracker.domain

import app.wallettracker.data.Chain

/** The chains a wallet can be added for, each with its address check. */
object WalletAddress {
    val chains = listOf(Chain.BITCOIN, Chain.ETHEREUM, Chain.SOLANA)

    fun isValid(chain: Chain, input: String): Boolean = when (chain) {
        Chain.BITCOIN -> BtcAddress.isValid(input) || BtcXpub.isValid(input)
        Chain.ETHEREUM -> EthAddress.isValid(input)
        Chain.SOLANA -> SolAddress.isValid(input)
    }
}

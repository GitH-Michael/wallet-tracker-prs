package app.wallettracker.data

import app.wallettracker.data.CryptoSources.firstAnswer
import app.wallettracker.data.CryptoSources.rpc
import app.wallettracker.data.CryptoSources.rpcQuantity
import app.wallettracker.data.CryptoSources.torRequest
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger

/**
 * Ethereum wallets: ETH and ERC-20 tokens, through Tor.
 * Primary: ETH from publicnode's JSON-RPC (Blockscout's slow address call if that fails), every token held from
 * Blockscout. Fallback: publicnode alone, ETH plus `balanceOf` for the [known] tokens. Any part failing fails
 * the whole fetch, so the wallet keeps its last holdings.
 * Tokens are priced only by contract, from [known]: any other token (spam, or a fake "USDC") is kept unpriced.
 */
object Ethereum {
    /** A token we trust: its contract, the symbol the price sources know it by, its decimals. */
    data class Token(val contract: String, val symbol: String, val name: String, val priceKey: String, val decimals: Int)

    /** Contracts checked against Blockscout's token pages and the recorded replies in test/resources/crypto. */
    val known = listOf(
        Token("0xC02aaA39b223FE8D0A0e5C4F27eAD9083C756Cc2", "WETH", "Wrapped Ether", "ETH", 18),
        Token("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", "USDC", "USD Coin", "USDC", 6),
        Token("0xdAC17F958D2ee523a2206206994597C13D831ec7", "USDT", "Tether USD", "USDT", 6),
        Token("0x6B175474E89094C44Da98b954EedeAC495271d0F", "DAI", "Dai Stablecoin", "DAI", 18),
        Token("0x2260FAC5E5542a773Aa44fBCfeDf7C193bc2C599", "WBTC", "Wrapped BTC", "BTC", 8),
        Token("0x514910771AF9Ca656af840dff83E8264EcF986CA", "LINK", "Chainlink", "LINK", 18),
    )
    private val byContract = known.associateBy { it.contract.lowercase() }

    private const val BLOCKSCOUT = "https://eth.blockscout.com/api/v2/addresses/"
    private const val PUBLICNODE = "https://ethereum-rpc.publicnode.com"

    val source = WalletSource { address ->
        firstAnswer(
            {
                val eth = firstAnswer({ rpcBalance(address) }, { parseBlockscoutCoin(torRequest(BLOCKSCOUT + address)) }).value
                listOf(ether(eth)) + parseBlockscoutTokens(torRequest("$BLOCKSCOUT$address/token-balances"))
            },
            { listOf(ether(rpcBalance(address))) + known.mapNotNull { t -> balanceOf(t, address) } },
        ).value
    }

    private fun ether(amount: String) = AssetAmount("ETH", "Ether", amount)

    private fun rpcBalance(address: String) = weiToEth(rpc(PUBLICNODE, "eth_getBalance", JSONArray().put(address).put("latest")) as String)

    /** `balanceOf(address)` on the token's contract; null when it holds none. */
    private fun balanceOf(t: Token, address: String): AssetAmount? {
        val data = "0x70a08231" + address.removePrefix("0x").lowercase().padStart(64, '0')
        val call = JSONObject().put("to", t.contract).put("data", data)
        val raw = rpcQuantity(rpc(PUBLICNODE, "eth_call", JSONArray().put(call).put("latest")) as String)
        return if (raw.signum() == 0) null else AssetAmount(t.symbol, t.name, coinUnits(raw, t.decimals), t.contract, t.priceKey)
    }

    fun weiToEth(hex: String) = coinUnits(rpcQuantity(hex), 18)

    /** Blockscout's address reply: `coin_balance` in wei. */
    fun parseBlockscoutCoin(json: String) = coinUnits(BigInteger(JSONObject(json).getString("coin_balance")), 18)

    /**
     * Blockscout's token balances: ERC-20 tokens only. Known contracts get our symbol, decimals and price key;
     * the rest keep what Blockscout says and no price key. A token whose amount can't be read is left out.
     */
    fun parseBlockscoutTokens(json: String): List<AssetAmount> {
        val items = JSONArray(json)
        return (0 until items.length()).mapNotNull { i ->
            runCatching {
                val item = items.getJSONObject(i)
                val token = item.getJSONObject("token")
                if (token.optString("type") != "ERC-20") return@runCatching null
                val contract = token.getString("address_hash")
                val raw = BigInteger(item.getString("value"))
                val k = byContract[contract.lowercase()]
                if (k != null) {
                    AssetAmount(k.symbol, k.name, coinUnits(raw, k.decimals), k.contract, k.priceKey)
                } else {
                    val decimals = token.getString("decimals").toInt()
                    require(decimals in 0..255)
                    val symbol = token.optString("symbol").take(20).ifBlank { "?" }
                    AssetAmount(symbol, token.optString("name").take(60).ifBlank { symbol }, coinUnits(raw, decimals), contract, null)
                }
            }.getOrNull()
        }
    }

}

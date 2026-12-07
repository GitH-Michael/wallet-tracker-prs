package app.wallettracker.data

import app.wallettracker.data.CryptoSources.firstAnswer
import app.wallettracker.data.CryptoSources.rpc
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger

/**
 * Solana wallets: SOL and SPL tokens of both token programs, through Tor.
 * SOL: mainnet RPC, publicnode if that fails (a 429 "busy" included). Tokens: mainnet RPC only, no keyless fallback
 * exists (publicnode refuses token lists). Any part failing fails the whole fetch, so the wallet keeps its last holdings.
 * Tokens are priced only by mint, from [known]: any other token (spam, NFTs) is kept unpriced.
 */
object Solana {
    /** A token we trust: its mint, the symbol the price sources know it by. Decimals come from the reply. */
    data class Token(val mint: String, val symbol: String, val name: String, val priceKey: String)

    val known = listOf(
        Token("EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "USDC", "USD Coin", "USDC"),
        Token("Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB", "USDT", "Tether USD", "USDT"),
        Token("So11111111111111111111111111111111111111112", "wSOL", "Wrapped SOL", "SOL"),
    )
    private val byMint = known.associateBy { it.mint }

    private const val MAINNET = "https://api.mainnet-beta.solana.com"
    private const val PUBLICNODE = "https://solana-rpc.publicnode.com"
    private const val TOKEN_PROGRAM = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
    private const val TOKEN_2022 = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"

    val source = WalletSource { address ->
        val sol = firstAnswer({ balance(MAINNET, address) }, { balance(PUBLICNODE, address) }).value
        val tokens = listOf(TOKEN_PROGRAM, TOKEN_2022).flatMap { tokenAccounts(address, it) }
        listOf(AssetAmount("SOL", "Solana", sol)) + merge(tokens)
    }

    private fun balance(url: String, address: String) =
        lamports(rpc(url, "getBalance", JSONArray().put(address)) as JSONObject)

    private fun tokenAccounts(address: String, program: String): List<AssetAmount> {
        val params = JSONArray().put(address).put(JSONObject().put("programId", program)).put(JSONObject().put("encoding", "jsonParsed"))
        return accounts(rpc(MAINNET, "getTokenAccountsByOwner", params) as JSONObject)
    }

    /** A `getBalance` reply: lamports, 9 decimals. */
    fun parseBalance(json: String) = lamports(CryptoSources.rpcResult(json) as JSONObject)

    private fun lamports(result: JSONObject) = coinUnits(BigInteger.valueOf(result.getLong("value")), 9)

    /** A `getTokenAccountsByOwner` (jsonParsed) reply: tokens held, one per mint, empty accounts left out. */
    fun parseTokenAccounts(json: String) = merge(accounts(CryptoSources.rpcResult(json) as JSONObject))

    private fun accounts(result: JSONObject): List<AssetAmount> {
        val items = result.getJSONArray("value")
        return (0 until items.length()).mapNotNull { i ->
            runCatching {
                val info = items.getJSONObject(i).getJSONObject("account").getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
                val mint = info.getString("mint")
                val ta = info.getJSONObject("tokenAmount")
                val decimals = ta.getInt("decimals")
                require(decimals in 0..255)
                val raw = BigInteger(ta.getString("amount"))
                if (raw.signum() == 0) return@runCatching null
                val k = byMint[mint]
                AssetAmount(k?.symbol ?: (mint.take(4) + "…"), k?.name ?: mint, BigDecimal(raw, decimals).toPlainString(), mint, k?.priceKey)
            }.getOrNull()
        }
    }

    /** Several accounts can hold the same mint: one amount per mint. */
    private fun merge(tokens: List<AssetAmount>): List<AssetAmount> =
        tokens.groupBy { it.contract }.values.map { same ->
            val sum = same.fold(BigDecimal.ZERO) { acc, t -> acc + BigDecimal(t.amount) }
            same.first().copy(amount = exactDecimal(sum))
        }
}

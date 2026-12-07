package app.wallettracker.data

import org.json.JSONArray
import app.wallettracker.domain.BtcXpub
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URL
import java.security.SecureRandom

/**
 * One asset a wallet holds, as a wallet source reports it. [amount] is an exact decimal in whole units.
 * [priceKey] is the symbol the price sources know it by; null = never priced (unknown tokens, spam): kept, not counted.
 */
data class AssetAmount(val symbol: String, val name: String, val amount: String, val contract: String? = null, val priceKey: String? = symbol)

/** A chain's wallet source: watch key → what it holds. Throws when no server answered. */
fun interface WalletSource {
    fun fetch(watchKey: String): List<AssetAmount>
}

/** A price source: asset symbols → EUR price of one unit (exact decimal). Unknown symbols are left out. */
fun interface PriceSource {
    fun pricesEur(symbols: Set<String>): Map<String, String>

    /** The prices and which source answered; a source that doesn't say (a test's fake) needs no credit. */
    fun quote(symbols: Set<String>): PriceQuote = PriceQuote(pricesEur(symbols), null)
}

/** Who gave a set of prices, by [label]; [needsCredit]: its prices must be credited on screen (CoinGecko's free tier). */
enum class PriceProvider(val label: String, val needsCredit: Boolean) {
    KRAKEN("Kraken", false),
    COINGECKO("CoinGecko", true),
}

/** Prices with the provider that gave them (null: unknown, a test's fake). */
data class PriceQuote(val prices: Map<String, String>, val source: PriceProvider?) {
    val needsCredit: Boolean get() = source?.needsCredit == true
}

/** A coin amount of [raw] smallest units with [decimals] decimals, as an exact decimal without trailing zeros. */
fun coinUnits(raw: BigInteger, decimals: Int): String = exactDecimal(BigDecimal(raw, decimals))

/** [sats] as an amount of Bitcoin. */
fun btcAmount(sats: Long) = AssetAmount("BTC", "Bitcoin", coinUnits(BigInteger.valueOf(sats), 8))

/** The plain form of an exact decimal, without trailing zeros (`1.50E+3` → `1500`). */
fun exactDecimal(d: BigDecimal): String = d.stripTrailingZeros().toPlainString()

/** A value and which try gave it: 0 the primary, 1 the first fallback. */
data class Answer<T>(val value: T, val index: Int)

/**
 * The real sources. Every request goes through the
 * app's Tor route ([RatesOnline.getViaTor]); only the address, or the list of coins, leaves the phone.
 * Tests (and the journey tests on the emulator, which has no Tor) swap [walletSource] and [priceSource].
 */
object CryptoSources {
    val bitcoin = WalletSource { watchKey ->
        val xpub = BtcXpub.parse(watchKey)
        if (xpub != null) {
            BtcXpubSource.fetch(xpub) { a -> BtcXpubSource.parseStats(esploraAddress(a)) }
        } else {
            parseEsplora(esploraAddress(watchKey))
        }
    }

    /** One address's Esplora reply: mempool's onion, else emzy. */
    private fun esploraAddress(address: String): String = firstAnswer(
        { torRequest("http://$MEMPOOL_ONION/api/address/$address") },
        { torRequest("https://mempool.emzy.de/api/address/$address") },
    ).value

    val prices: PriceSource = object : PriceSource {
        override fun pricesEur(symbols: Set<String>) = quote(symbols).prices
        override fun quote(symbols: Set<String>): PriceQuote {
            val a = firstAnswer(
                { parseKraken(torRequest(KRAKEN_URL), symbols) },
                { parseCoinGecko(torRequest(COINGECKO_URL), symbols) },
            )
            return PriceQuote(a.value, listOf(PriceProvider.KRAKEN, PriceProvider.COINGECKO)[a.index])
        }
    }

    /** The wallet source of each chain. */
    val defaultWalletSource: (Chain) -> WalletSource = { when (it) { Chain.BITCOIN -> bitcoin; Chain.ETHEREUM -> Ethereum.source; Chain.SOLANA -> Solana.source } }
    @Volatile var walletSource: (Chain) -> WalletSource = defaultWalletSource
    @Volatile var priceSource: PriceSource = prices

    private const val MEMPOOL_ONION = "mempoolhqx4isw62xs7abwphsq7ldayuidyx2v2oethdhhj6mlo2r6ad.onion"
    /** A fixed list of coins, not only the ones owned: the server learns less. */
    private const val KRAKEN_URL = "https://api.kraken.com/0/public/Ticker?pair=XBTEUR,ETHEUR,SOLEUR,XMREUR,LINKEUR,USDCEUR,USDTEUR,DAIEUR"
    private const val COINGECKO_URL = "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana,monero,chainlink,usd-coin,tether,dai&vs_currencies=eur"
    private val geckoIds = mapOf("BTC" to "bitcoin", "ETH" to "ethereum", "SOL" to "solana", "XMR" to "monero",
        "LINK" to "chainlink", "USDC" to "usd-coin", "USDT" to "tether", "DAI" to "dai")

    /** Esplora / mempool.space address reply: confirmed plus unconfirmed balance, sats → BTC. */
    fun parseEsplora(json: String): List<AssetAmount> = listOf(btcAmount(BtcXpubSource.parseStats(json).sats))

    /** Kraken's ticker: price = last trade (`c[0]`); Kraken names Bitcoin XBT and some pairs X…Z…. */
    fun parseKraken(json: String, symbols: Set<String>): Map<String, String> {
        val o = JSONObject(json)
        val errors = o.optJSONArray("error")
        require(errors == null || errors.length() == 0) { "Kraken: $errors" }
        val result = o.getJSONObject("result")
        return symbols.mapNotNull { sym ->
            val k = if (sym == "BTC") "XBT" else sym
            val pair = listOf("X${k}ZEUR", "${k}EUR").firstOrNull { result.has(it) } ?: return@mapNotNull null
            sym to exactDecimal(BigDecimal(result.getJSONObject(pair).getJSONArray("c").getString(0)))
        }.toMap()
    }

    /** CoinGecko's simple price: `{"bitcoin":{"eur":56143}}`. */
    fun parseCoinGecko(json: String, symbols: Set<String>): Map<String, String> {
        val o = JSONObject(json)
        return symbols.mapNotNull { sym ->
            val eur = geckoIds[sym]?.let { o.optJSONObject(it) }?.opt("eur") ?: return@mapNotNull null
            sym to exactDecimal(BigDecimal(eur.toString()))
        }.toMap()
    }

    private val random = SecureRandom()

    /**
     * GET (or, with [jsonBody], a JSON POST) through Tor, with one retry on a new circuit (a fresh SOCKS
     * login, which Orbot isolates): single tries through Tor sometimes time out. Orbot not answering ends it at once.
     */
    internal fun torRequest(url: String, jsonBody: String? = null): String {
        var last: Exception? = null
        repeat(2) {
            try {
                val login = "wt" + random.nextLong().toULong().toString(16)
                return RatesOnline.getViaTor(URL(url), login to "x", jsonBody)
            } catch (e: RatesOnline.TorUnavailable) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last!!
    }

    /** One JSON-RPC 2.0 call (any chain) through Tor, POSTed by [torRequest]; returns its `result`. */
    internal fun rpc(url: String, method: String, params: JSONArray): Any =
        rpcResult(torRequest(url, JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params).toString()))

    /** A JSON-RPC reply's `result`; an `error` (or no result) throws. */
    fun rpcResult(json: String): Any {
        val o = JSONObject(json)
        require(!o.has("error")) { "RPC: ${o.opt("error")}" }
        require(o.has("result")) { "RPC: no result" }
        return o.get("result")
    }

    /** An Ethereum-style hex quantity (`0x…`) as a whole number. */
    fun rpcQuantity(hex: String): BigInteger {
        val digits = hex.removePrefix("0x")
        return if (digits.isEmpty()) BigInteger.ZERO else BigInteger(digits, 16)
    }

    /** The primary's answer, else the fallback's, with which one answered. Orbot not answering ends it at once. */
    internal fun <T> firstAnswer(vararg tries: () -> T): Answer<T> {
        var last: Exception? = null
        for ((i, t) in tries.withIndex()) {
            try {
                return Answer(t(), i)
            } catch (e: RatesOnline.TorUnavailable) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last!!
    }
}

package app.wallettracker.data

import org.json.JSONObject
import java.math.BigDecimal
import java.net.URL
import java.security.SecureRandom

data class PriceQuote(val prices: Map<String, String>, val source: String)

object CryptoPrices {
    const val KRAKEN = "Kraken"
    const val COINGECKO = "CoinGecko"

    val coins = listOf("BTC", "ETH", "SOL", "XMR", "LINK", "USDC", "USDT", "DAI")

    private const val KRAKEN_URL =
        "https://api.kraken.com/0/public/Ticker?pair=XBTEUR,ETHEUR,SOLEUR,XMREUR,LINKEUR,USDCEUR,USDTEUR,DAIEUR"
    private const val COINGECKO_URL =
        "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana,monero,chainlink,usd-coin,tether,dai&vs_currencies=eur"
    private val geckoIds = mapOf(
        "BTC" to "bitcoin", "ETH" to "ethereum", "SOL" to "solana", "XMR" to "monero",
        "LINK" to "chainlink", "USDC" to "usd-coin", "USDT" to "tether", "DAI" to "dai",
    )

    @Volatile var fetch: (String) -> String = ::torRequest

    fun quote(): PriceQuote = try {
        PriceQuote(parseKraken(fetch(KRAKEN_URL)), KRAKEN)
    } catch (e: RatesOnline.TorUnavailable) {
        throw e
    } catch (e: Exception) {
        PriceQuote(parseCoinGecko(fetch(COINGECKO_URL)), COINGECKO)
    }

    fun parseKraken(json: String): Map<String, String> {
        val o = JSONObject(json)
        val errors = o.optJSONArray("error")
        require(errors == null || errors.length() == 0) { "Kraken: $errors" }
        val result = o.getJSONObject("result")
        return coins.mapNotNull { sym ->
            val k = if (sym == "BTC") "XBT" else sym
            val pair = listOf("X${k}ZEUR", "${k}EUR").firstOrNull { result.has(it) } ?: return@mapNotNull null
            sym to exact(BigDecimal(result.getJSONObject(pair).getJSONArray("c").getString(0)))
        }.toMap()
    }

    fun parseCoinGecko(json: String): Map<String, String> {
        val o = JSONObject(json)
        return coins.mapNotNull { sym ->
            val eur = geckoIds[sym]?.let { o.optJSONObject(it) }?.opt("eur") ?: return@mapNotNull null
            sym to exact(BigDecimal(eur.toString()))
        }.toMap()
    }

    fun apply(holdings: List<Holding>, quote: PriceQuote, at: Long): List<Holding> = holdings.map { h ->
        val p = quote.prices[h.symbol]
        if (p == null || h.priceTyped) h else h.copy(priceEur = p, pricedAt = at, priceSource = quote.source)
    }

    fun exact(d: BigDecimal): String = d.stripTrailingZeros().toPlainString()

    private val random = SecureRandom()

    private fun torRequest(url: String): String {
        var last: Exception? = null
        repeat(2) {
            try {
                val login = "wt" + random.nextLong().toULong().toString(16)
                return RatesOnline.getViaTor(URL(url), login to "x")
            } catch (e: RatesOnline.TorUnavailable) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last!!
    }
}

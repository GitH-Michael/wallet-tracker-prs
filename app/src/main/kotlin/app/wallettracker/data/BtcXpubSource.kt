package app.wallettracker.data

import app.wallettracker.domain.BtcXpub
import org.json.JSONObject

/** One address's state as an Esplora server reports it: net balance in sats, and whether it ever had a transaction. */
data class AddressStats(val sats: Long, val used: Boolean)

/**
 * A watched xpub/ypub/zpub: its addresses are derived on the phone, receive (m/0/i) and change (m/1/i) chains,
 * each until [GAP] addresses in a row are unused; only the addresses are asked of the server, never the key.
 * Any address query failing fails the whole fetch (no partial sum), so the last holdings stay.
 */
object BtcXpubSource {
    const val GAP = 20

    /** Sums the used addresses of [key], asking [lookup] about one address at a time. */
    fun fetch(key: BtcXpub, lookup: (String) -> AddressStats): List<AssetAmount> {
        var sats = 0L
        for (chain in 0..1) {
            var unused = 0
            for (address in key.addresses(chain)) {
                val s = lookup(address)
                if (s.used) unused = 0 else unused++
                sats += s.sats
                if (unused >= GAP) break
            }
        }
        return listOf(btcAmount(sats))
    }

    /** Esplora / mempool.space address reply → its stats. */
    fun parseStats(json: String): AddressStats {
        val o = JSONObject(json)
        fun net(stats: String) = o.optJSONObject(stats)?.let { it.getLong("funded_txo_sum") - it.getLong("spent_txo_sum") } ?: 0L
        fun txs(stats: String) = o.optJSONObject(stats)?.optLong("tx_count") ?: 0L
        return AddressStats(net("chain_stats") + net("mempool_stats"), txs("chain_stats") + txs("mempool_stats") > 0)
    }
}

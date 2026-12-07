package app.wallettracker.data

import app.wallettracker.AppClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Brings crypto wallets up to date: each active wallet one after another through its chain's
 * wallet source, then all their prices in one batch. Archived wallets are left alone. A wallet
 * whose source fails keeps its last holdings; if no price answers, every wallet keeps its last value.
 * Runs only when the app comes to the foreground (or on request), never on a timer.
 */
object WalletRefresh {
    /** At most one automatic refresh in this many milliseconds. */
    const val MIN_GAP_MS = 5 * 60_000L
    @Volatile internal var lastRun = 0L
    private val running = Mutex()

    /** The automatic refresh when the app opens: skipped if one ran in the last few minutes. */
    suspend fun onForeground(repo: Repository, now: Long = AppClock.millis()) {
        if (now - lastRun < MIN_GAP_MS) return
        lastRun = now
        refresh(repo, now, skipIfBusy = true)
    }

    /**
     * Refreshes every active wallet; returns how many were updated. Throws [RatesOnline.TorUnavailable].
     * [skipIfBusy]: the automatic refresh gives up while one runs; an explicit one (a wallet just added) waits for it.
     */
    suspend fun refresh(
        repo: Repository, now: Long = AppClock.millis(), skipIfBusy: Boolean = false, only: Long? = null,
    ): Int = withContext(Dispatchers.IO) {
        if (skipIfBusy) { if (!running.tryLock()) return@withContext 0 } else running.lock()
        try {
            val wallets = repo.data.value.accounts.filter { it.isWallet && !it.archived && it.chain != null && (only == null || it.id == only) }
            val found = LinkedHashMap<Long, List<AssetAmount>>()
            var torDown: RatesOnline.TorUnavailable? = null
            for (w in wallets) {
                val source = CryptoSources.walletSource(w.chain!!)
                if (torDown != null) { record(w.id, WalletStatus.TOR_DOWN, now); continue }
                try {
                    found[w.id] = source.fetch(w.watchKey)
                } catch (e: RatesOnline.TorUnavailable) {
                    torDown = e
                    record(w.id, WalletStatus.TOR_DOWN, now)
                } catch (e: Exception) {
                    record(w.id, WalletStatus.SERVER_BUSY, now) // keeps its last holdings
                }
            }
            if (found.isEmpty()) torDown?.let { throw it }
            if (found.isEmpty()) return@withContext 0
            val quote = try {
                CryptoSources.priceSource.quote(found.values.flatten().mapNotNull { it.priceKey }.toSet())
            } catch (e: Exception) {
                // No price: every wallet keeps its last holdings and value.
                val status = if (e is RatesOnline.TorUnavailable) WalletStatus.TOR_DOWN else WalletStatus.SERVER_BUSY
                for (id in found.keys) record(id, status, now)
                if (e is RatesOnline.TorUnavailable) throw e
                return@withContext 0
            }
            val prices = quote.prices
            val old = repo.data.value.holdings
            for ((id, assets) in found) {
                repo.setHoldings(id, assets.map { a ->
                    // A price reply without this asset keeps its last known price, not 0; no price key, no price.
                    // A kept price keeps its own source (and so its credit).
                    val fresh = a.priceKey?.let { prices[it] }
                    val kept = old.firstOrNull { it.accountId == id && it.symbol == a.symbol && it.contract == a.contract }
                    when {
                        a.priceKey == null -> Holding(id, a.symbol, a.name, a.contract, a.amount, null, now)
                        fresh != null -> Holding(id, a.symbol, a.name, a.contract, a.amount, fresh, now, quote.source)
                        else -> Holding(id, a.symbol, a.name, a.contract, a.amount, kept?.priceEur, now, kept?.priceSource)
                    }
                })
                _results.value = _results.value + (id to WalletResult(WalletStatus.OK, now, quote.source))
            }
            found.size
        } finally {
            running.unlock()
        }
    }

    /**
     * The manual refresh of one wallet: never throws, returns how it went for the screen's message
     * ([WalletStatus.TOR_DOWN] → "open Orbot", [WalletStatus.SERVER_BUSY] → "server busy, try later").
     */
    suspend fun refreshWallet(repo: Repository, accountId: Long, now: Long = AppClock.millis()): WalletStatus {
        try {
            refresh(repo, now, only = accountId)
        } catch (e: RatesOnline.TorUnavailable) {
            record(accountId, WalletStatus.TOR_DOWN, now)
        } catch (e: Exception) {
            record(accountId, WalletStatus.SERVER_BUSY, now)
        }
        return _results.value[accountId]?.status ?: WalletStatus.SERVER_BUSY
    }

    private val _results = MutableStateFlow<Map<Long, WalletResult>>(emptyMap())

    /** Each wallet's last refresh result, by account id; in memory only (the app refreshes on start). */
    val results: StateFlow<Map<Long, WalletResult>> = _results.asStateFlow()

    /** Forgets every result (tests start clean, like [lastRun]). */
    internal fun clearResults() { _results.value = emptyMap() }

    /** A failure keeps the price source of the prices still shown, so their credit stays. */
    private fun record(id: Long, status: WalletStatus, now: Long) {
        _results.value = _results.value + (id to WalletResult(status, now, _results.value[id]?.priceSource))
    }
}

enum class WalletStatus { OK, TOR_DOWN, SERVER_BUSY }

/**
 * How a wallet's last refresh went, at [at]. [priceSource]: who gave the prices now shown (null: unknown);
 * on a failure the holdings and their prices stay, so it stays too.
 */
data class WalletResult(val status: WalletStatus, val at: Long, val priceSource: PriceProvider?) {
    val needsCredit: Boolean get() = priceSource?.needsCredit == true
}

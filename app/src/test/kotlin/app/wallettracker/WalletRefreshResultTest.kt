package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceProvider
import app.wallettracker.data.PriceQuote
import app.wallettracker.data.PriceSource
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.data.WalletStatus
import app.wallettracker.domain.Calc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread

/** Ticket #15 (data part): fallbacks report which source answered; each wallet's refresh result is kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WalletRefreshResultTest {
    private lateinit var app: WalletApp
    private val genesis = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"
    private val hosts: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var proxy: ServerSocket? = null

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("crypto/$name")!!.readText()

    private val bank = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 10_000, color = 0)
    private fun wallet(id: Long) = Account(
        id = id, name = "Cold $id", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
        chain = Chain.BITCOIN, watchKey = genesis,
    )
    private val btc = WalletSource { listOf(AssetAmount("BTC", "Bitcoin", "0.5")) }
    private val kraken = PriceSource { s -> mapOf("BTC" to "56152.8").filterKeys { it in s } }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        WalletRefresh.lastRun = 0
        WalletRefresh.clearResults()
        CryptoSources.walletSource = { btc }
        CryptoSources.priceSource = kraken
    }

    @After
    fun tearDown() {
        proxy?.close()
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
        RatesOnline.socksPort = 9050
        RatesOnline.openTls = RatesOnline.defaultTls
        WalletRefresh.clearResults()
    }

    private fun twoWallets() = runBlocking {
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2), wallet(3)), mainCurrency = "EUR"))
        WalletRefresh.refresh(app.repo, now = 1_000)
    }

    // ------------------------------------------------------------ fallbacks, with fakes

    @Test
    fun primaryFailsThenTheFallbackAnswersAndSaysSo() {
        val got = CryptoSources.firstAnswer({ error("primary down") }, { "fallback" })
        assertEquals("fallback", got.value)
        assertEquals(1, got.index)
        assertEquals(0, CryptoSources.firstAnswer({ "primary" }, { error("unused") }).index)
    }

    @Test
    fun torDownStopsAtTheFirstSourceWithoutTryingTheFallback() {
        var fallbackTried = false
        val e = runCatching {
            CryptoSources.firstAnswer({ throw RatesOnline.TorUnavailable() }, { fallbackTried = true; 1 })
        }.exceptionOrNull()
        assertTrue("$e", e is RatesOnline.TorUnavailable)
        assertTrue(!fallbackTried)
    }

    @Test
    fun aFakePriceSourceCountsAsNoCreditNeeded() {
        val q = kraken.quote(setOf("BTC"))
        assertEquals(mapOf("BTC" to "56152.8"), q.prices)
        assertTrue(!q.needsCredit)
    }

    // ------------------------------------------------------------ fallbacks, with the recorded replies

    /** SOCKS5 proxy: hosts in [down] get the connection dropped; the others get [replies]' fixture. */
    private fun startProxy(down: Set<String>, replies: Map<String, String>): Int {
        val server = ServerSocket(0)
        proxy = server
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { s.use { serve(it, down, replies) } }
            }
        }
        return server.localPort
    }

    private fun serve(s: Socket, down: Set<String>, replies: Map<String, String>) {
        val i = s.getInputStream()
        val o = s.getOutputStream()
        i.readNBytes(3)
        o.write(byteArrayOf(5, 2))
        i.readNBytes(1)
        i.readNBytes(i.read())
        i.readNBytes(i.read())
        o.write(byteArrayOf(1, 0))
        val head = i.readNBytes(5)
        val host = String(i.readNBytes(head[4].toInt()))
        i.readNBytes(2)
        hosts += host
        if (down.any { host.endsWith(it) }) return
        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        val req = StringBuilder()
        while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
        val body = fixture(replies.entries.first { host.endsWith(it.key) }.value).toByteArray()
        o.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body)
        o.flush()
    }

    @Test
    fun mempoolDownMeansEmzyAnswers() {
        RatesOnline.socksPort = startProxy(setOf(".onion"), mapOf("mempool.emzy.de" to "btc-emzy-address.json"))
        RatesOnline.openTls = { sock, _ -> sock }
        assertEquals("57.72122916", CryptoSources.bitcoin.fetch(genesis).single().amount)
        assertTrue(hosts.toString(), hosts.first().endsWith(".onion"))
        assertEquals("mempool.emzy.de", hosts.last())
    }

    @Test
    fun krakenDownMeansCoinGeckoAnswersAndNeedsItsCredit() {
        RatesOnline.socksPort = startProxy(setOf("api.kraken.com"), mapOf("api.coingecko.com" to "price-coingecko-simple.json"))
        RatesOnline.openTls = { sock, _ -> sock }
        val q = CryptoSources.prices.quote(setOf("BTC"))
        assertEquals(mapOf("BTC" to "56143"), q.prices)
        assertEquals(PriceProvider.COINGECKO, q.source)
        assertTrue(q.needsCredit)
    }

    @Test
    fun krakenAnsweringNeedsNoCredit() {
        RatesOnline.socksPort = startProxy(emptySet(), mapOf("api.kraken.com" to "price-kraken-ticker.json"))
        RatesOnline.openTls = { sock, _ -> sock }
        val q = CryptoSources.prices.quote(setOf("BTC"))
        assertEquals(PriceProvider.KRAKEN, q.source)
        assertTrue(!q.needsCredit)
        assertEquals(listOf("api.kraken.com"), hosts.toList())
    }

    // ------------------------------------------------------------ each wallet's result

    @Test
    fun aGoodRefreshIsRecordedWithItsTimeAndPriceSource() {
        twoWallets()
        val r = WalletRefresh.results.value[2]!!
        assertEquals(WalletStatus.OK, r.status)
        assertEquals(1_000L, r.at)
        assertTrue(!r.needsCredit)
    }

    @Test
    fun pricesFromCoinGeckoAreRecordedForTheCreditLine() {
        CryptoSources.priceSource = object : PriceSource {
            override fun pricesEur(symbols: Set<String>) = quote(symbols).prices
            override fun quote(symbols: Set<String>) = PriceQuote(mapOf("BTC" to "56143"), PriceProvider.COINGECKO)
        }
        twoWallets()
        assertTrue(WalletRefresh.results.value[2]!!.needsCredit)
    }

    @Test
    fun serverErrorIsRecordedAndKeepsTheLastValue() = runBlocking {
        twoWallets()
        CryptoSources.walletSource = { WalletSource { error("503") } }
        assertEquals(WalletStatus.SERVER_BUSY, WalletRefresh.refreshWallet(app.repo, 2, now = 2_000))
        assertEquals(WalletStatus.SERVER_BUSY, WalletRefresh.results.value[2]!!.status)
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[2])
        assertEquals(1_000L, app.repo.data.value.holdings.first { it.accountId == 2L }.refreshedAt)
        assertEquals("the other wallet was not asked", WalletStatus.OK, WalletRefresh.results.value[3]!!.status)
    }

    @Test
    fun priceFailureKeepsEveryWalletsHoldings() = runBlocking {
        twoWallets()
        CryptoSources.walletSource = { WalletSource { listOf(AssetAmount("BTC", "Bitcoin", "9")) } }
        CryptoSources.priceSource = PriceSource { error("busy") }
        assertEquals(0, WalletRefresh.refresh(app.repo, now = 2_000))
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[2])
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[3])
        assertEquals(WalletStatus.SERVER_BUSY, WalletRefresh.results.value[3]!!.status)
    }

    @Test
    fun torDownOnManualRefreshIsReportedAndKeepsTheLastValue() = runBlocking {
        twoWallets()
        RatesOnline.socksPort = ServerSocket(0).use { it.localPort } // nothing listens: Orbot off
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        assertEquals(WalletStatus.TOR_DOWN, WalletRefresh.refreshWallet(app.repo, 2))
        assertEquals(WalletStatus.TOR_DOWN, WalletRefresh.results.value[2]!!.status)
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[2])
    }

    @Test
    fun aFailedRefreshKeepsTheCreditOfThePricesStillShown() = runBlocking {
        CryptoSources.priceSource = object : PriceSource {
            override fun pricesEur(symbols: Set<String>) = quote(symbols).prices
            override fun quote(symbols: Set<String>) = PriceQuote(mapOf("BTC" to "56143"), PriceProvider.COINGECKO)
        }
        twoWallets()
        CryptoSources.walletSource = { WalletSource { error("503") } }
        WalletRefresh.refreshWallet(app.repo, 2)
        assertTrue(WalletRefresh.results.value[2]!!.needsCredit)
    }

    /** Ticket #30: each saved price keeps who gave it; a price kept from an earlier refresh keeps its source too. */
    @Test
    fun holdingsKeepTheSourceOfTheirPrice() = runBlocking {
        CryptoSources.priceSource = object : PriceSource {
            override fun pricesEur(symbols: Set<String>) = quote(symbols).prices
            override fun quote(symbols: Set<String>) = PriceQuote(mapOf("BTC" to "56143"), PriceProvider.COINGECKO)
        }
        twoWallets()
        assertEquals(PriceProvider.COINGECKO, app.repo.data.value.holdings.first { it.accountId == 2L }.priceSource)
        CryptoSources.priceSource = object : PriceSource {
            override fun pricesEur(symbols: Set<String>) = quote(symbols).prices
            override fun quote(symbols: Set<String>) = PriceQuote(emptyMap(), PriceProvider.KRAKEN) // BTC missing: the old price stays
        }
        WalletRefresh.refresh(app.repo, now = 2_000)
        val h = app.repo.data.value.holdings.first { it.accountId == 2L }
        assertEquals("56143", h.priceEur)
        assertEquals(PriceProvider.COINGECKO, h.priceSource)
    }

    @Test
    fun noResultBeforeTheFirstRefresh() {
        assertNull(WalletRefresh.results.value[2])
    }
}

package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Backup
import app.wallettracker.data.Holding
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.Rate
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.domain.Calc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Ticket #14: a watched Bitcoin address, its sources, refresh, value in the balances, and Tor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoWalletTest {
    private lateinit var app: WalletApp
    private val genesis = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"
    private val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var proxy: ServerSocket? = null

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("crypto/$name")!!.readText()

    private val bank = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 10_000, color = 0)
    private fun wallet(id: Long, archived: Boolean = false) = Account(
        id = id, name = "Cold $id", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
        chain = Chain.BITCOIN, watchKey = genesis, archived = archived,
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        WalletRefresh.lastRun = 0
        CryptoSources.walletSource = { WalletSource { listOf(AssetAmount("BTC", "Bitcoin", "0.5")) } }
        CryptoSources.priceSource = PriceSource { s -> mapOf("BTC" to "56152.8").filterKeys { it in s } }
    }

    @After
    fun tearDown() {
        proxy?.close()
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
        RatesOnline.socksPort = 9050
        RatesOnline.openTls = RatesOnline.defaultTls
    }

    // ------------------------------------------------------------ parsing the recorded replies

    @Test
    fun parsesMempoolAndEmzy() {
        for (f in listOf("btc-mempool-address.json", "btc-emzy-address.json")) {
            assertEquals(listOf(AssetAmount("BTC", "Bitcoin", "57.72122916")), CryptoSources.parseEsplora(fixture(f)))
        }
    }

    @Test
    fun parsesKrakenAndCoinGecko() {
        assertEquals(mapOf("BTC" to "56152.8"), CryptoSources.parseKraken(fixture("price-kraken-ticker.json"), setOf("BTC", "DOGE")))
        assertEquals(mapOf("BTC" to "56143"), CryptoSources.parseCoinGecko(fixture("price-coingecko-simple.json"), setOf("BTC", "DOGE")))
    }

    // ------------------------------------------------------------ refresh with fake sources

    @Test
    fun brokenHoldingFromBackupCountsAsNoValue() {
        val good = AppData(
            accounts = listOf(bank, wallet(2)), mainCurrency = "EUR",
            holdings = listOf(
                Holding(2, "BTC", amount = "0.5", priceEur = "56152.8"),
                Holding(2, "ETH", amount = "1", priceEur = "2000"),
            ),
        )
        val root = org.json.JSONObject(Backup.export(good))
        val hs = root.getJSONArray("holdings")
        (0 until hs.length()).map { hs.getJSONObject(it) }.forEach {
            if (it.getString("symbol") == "BTC") it.put("amount", "x") else it.put("priceEur", "oops")
        }
        val d = Backup.import(root.toString())
        assertEquals("x", d.holdings.first { it.symbol == "BTC" }.amount) // the edit reached the import
        assertEquals(null, d.holdings.first().valueCents)
        assertEquals(0L, d.walletValue(2))
        assertEquals(0L, Calc.balances(d)[2])
        assertEquals(10_000L, Calc.totalInMain(d))
    }

    @Test
    fun walletValueShowsInBalancesAndHomeTotal() = runBlocking {
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2)), mainCurrency = "EUR"))
        assertEquals(1, WalletRefresh.refresh(app.repo))
        val d = app.repo.data.value
        assertEquals(2_807_640L, Calc.balances(d)[2])
        assertEquals(10_000L + 2_807_640L, Calc.totalInMain(d))
    }

    @Test
    fun archivedWalletIsNotCountedNorRefreshed() = runBlocking {
        val calls = AtomicInteger()
        CryptoSources.walletSource = { WalletSource { calls.incrementAndGet(); listOf(AssetAmount("BTC", "Bitcoin", "1")) } }
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2, archived = true)), mainCurrency = "EUR"))
        assertEquals(0, WalletRefresh.refresh(app.repo))
        assertEquals(0, calls.get())
        // Even with old holdings in it, an archived wallet stays out of the total.
        app.repo.setHoldings(2, listOf(Holding(2, "BTC", "Bitcoin", null, "1", "50000", 1)))
        assertEquals(10_000L, Calc.totalInMain(app.repo.data.value))
    }

    @Test
    fun valueFollowsTheMainCurrency() = runBlocking {
        val usdBank = bank.copy(currency = "USD")
        app.repo.replaceAll(AppData(accounts = listOf(usdBank, wallet(2)), mainCurrency = "USD", rates = mapOf("EUR" to Rate("EUR", 0.5))))
        WalletRefresh.refresh(app.repo)
        val d = app.repo.data.value
        assertEquals(10_000L + d.fx.toMain(2_807_640L, "EUR"), Calc.totalInMain(d))
        assertNotEquals(2_807_640L, d.fx.toMain(2_807_640L, "EUR"))
    }

    @Test
    fun failedSourceKeepsTheOldValue() = runBlocking {
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2)), mainCurrency = "EUR"))
        WalletRefresh.refresh(app.repo)
        CryptoSources.walletSource = { WalletSource { error("down") } }
        assertEquals(0, WalletRefresh.refresh(app.repo))
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[2])
    }

    @Test
    fun priceReplyWithoutTheAssetKeepsTheOldPrice() = runBlocking {
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2)), mainCurrency = "EUR"))
        WalletRefresh.refresh(app.repo)
        CryptoSources.priceSource = PriceSource { emptyMap() }
        assertEquals(1, WalletRefresh.refresh(app.repo))
        assertEquals(2_807_640L, Calc.balances(app.repo.data.value)[2])
    }

    @Test
    fun walletsAreNotOfferedForEntries() = runBlocking {
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2)), mainCurrency = "EUR"))
        assertEquals(listOf(1L), app.repo.data.value.entryAccounts.map { it.id })
    }

    // ------------------------------------------------------------ through Tor

    /** SOCKS5 with a login (RFC 1929); drops the first connection so the retry is seen; answers with the mempool fixture. */
    private fun startProxy(logins: MutableList<String>): Int {
        val server = ServerSocket(0)
        proxy = server
        val n = AtomicInteger()
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { s.use { serve(it, logins, n.getAndIncrement() == 0) } }
            }
        }
        return server.localPort
    }

    private fun serve(s: Socket, logins: MutableList<String>, drop: Boolean) {
        val i = s.getInputStream()
        val o = s.getOutputStream()
        val greet = i.readNBytes(3)
        assertEquals(2, greet[2].toInt()) // asks for the user name / password method
        o.write(byteArrayOf(5, 2))
        i.readNBytes(1)
        val user = String(i.readNBytes(i.read()))
        i.readNBytes(i.read())
        logins += user
        o.write(byteArrayOf(1, 0))
        val head = i.readNBytes(5)
        val host = String(i.readNBytes(head[4].toInt()))
        i.readNBytes(2)
        if (drop) return
        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        val req = StringBuilder()
        while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
        asked += host + " " + req.lineSequence().first()
        val body = fixture("btc-mempool-address.json").toByteArray()
        o.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body)
        o.flush()
    }

    @Test
    fun bitcoinGoesThroughTorWithOnlyTheAddress() {
        val logins = Collections.synchronizedList(mutableListOf<String>())
        RatesOnline.socksPort = startProxy(logins)
        RatesOnline.openTls = { sock, _ -> sock }
        val got = CryptoSources.bitcoin.fetch(genesis)
        assertEquals("57.72122916", got.single().amount)
        assertEquals(1, asked.size)
        val (host, line) = asked.single().split(" ", limit = 2)
        assertTrue(host, host.endsWith(".onion"))
        assertEquals("GET /api/address/$genesis HTTP/1.1", line)
        assertEquals("a fresh login on the retry", 2, logins.toSet().size)
    }

    @Test
    fun noOrbotMeansTorUnavailable() = runBlocking {
        RatesOnline.socksPort = ServerSocket(0).use { it.localPort }
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        app.repo.replaceAll(AppData(accounts = listOf(bank, wallet(2)), mainCurrency = "EUR"))
        val e = runCatching { WalletRefresh.refresh(app.repo) }.exceptionOrNull()
        assertTrue("$e", e is RatesOnline.TorUnavailable)
        assertEquals(0L, app.repo.data.value.walletValue(2))
        assertFalse(app.repo.data.value.holdings.any())
    }
}

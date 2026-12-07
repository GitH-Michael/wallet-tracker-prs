package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.Solana
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.domain.SolAddress
import app.wallettracker.domain.WalletAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/**
 * Ticket #18: Solana wallets, SOL and SPL tokens (both token programs), the SOL fallback, Tor.
 * The address is Binance's public hot wallet (crypto-sources.md); sol-mainnet-* and sol-publicnode-* were recorded
 * through Tor, sol-handwritten-* are written by hand in the same shape (USDC/wSOL amounts made up).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SolWalletTest {
    private lateinit var app: WalletApp
    private val binance = "9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM"
    private val usdc = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var proxy: ServerSocket? = null

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("crypto/$name")!!.readText()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        WalletRefresh.lastRun = 0
    }

    @After
    fun tearDown() {
        proxy?.close()
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
        RatesOnline.socksPort = 9050
        RatesOnline.openTls = RatesOnline.defaultTls
    }

    @Test
    fun solAddressIsBase58Of32Bytes() {
        assertTrue(SolAddress.isValid(binance))
        assertTrue(SolAddress.isValid("So11111111111111111111111111111111111111112"))
        assertTrue(SolAddress.isValid(" $binance "))
        assertFalse(SolAddress.isValid(binance.dropLast(3))) // too short
        assertFalse(SolAddress.isValid(binance + "AAAA")) // too long
        assertFalse(SolAddress.isValid(binance.replaceFirst('W', '0'))) // 0 isn't Base58
        assertFalse(SolAddress.isValid("0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe"))
        assertFalse(SolAddress.isValid(""))
        assertTrue(WalletAddress.isValid(Chain.SOLANA, binance))
        assertFalse(WalletAddress.isValid(Chain.BITCOIN, binance))
        assertTrue(Chain.SOLANA in WalletAddress.chains)
    }

    @Test
    fun parsesRecordedBalancesAndTokens() {
        assertEquals("9300003.431681669", Solana.parseBalance(fixture("sol-mainnet-getBalance.json")))
        assertEquals("9300003.431681669", Solana.parseBalance(fixture("sol-publicnode-getBalance.json")))
        val tokens = Solana.parseTokenAccounts(fixture("sol-mainnet-getTokenAccountsByOwner.json"))
        // five accounts, one holds nothing; none is a known mint, so none has a price key
        assertEquals(4, tokens.size)
        assertTrue(tokens.all { it.priceKey == null })
        val big = tokens.single { it.contract == "CHWqgrCM9BsRM6Mhd75sHbUsSNFNW8azTyjjqNLfK3Ue" }
        assertEquals("1253551151.8525", big.amount)
        val t22 = Solana.parseTokenAccounts(fixture("sol-handwritten-token2022.json")).single()
        assertEquals("2.5", t22.amount)
        assertEquals("2b1kV6DkPAnxd5ixfnxCpjxmKwqjjaYmCZfHsFu24GXo", t22.contract)
    }

    @Test
    fun knownMintsArePricedAndSummed() {
        val tokens = Solana.parseTokenAccounts(fixture("sol-handwritten-tokens-priced.json"))
        val u = tokens.single { it.contract == usdc }
        assertEquals("USDC", u.symbol)
        assertEquals("USDC", u.priceKey)
        assertEquals("1000.5", u.amount) // two accounts of the same mint
        val wsol = tokens.single { it.contract == "So11111111111111111111111111111111111111112" }
        assertEquals("SOL", wsol.priceKey)
        assertEquals("3", wsol.amount)
        assertNull(tokens.single { it.contract!!.endsWith("pump") }.priceKey)
        assertEquals(3, tokens.size) // the empty USDT account is dropped
    }

    private fun solWallet(id: Long) = Account(
        id = id, name = "Sol", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.SOLANA, watchKey = binance,
    )

    @Test
    fun solAndPricedTokensCountUnpricedAreKept() = runBlocking {
        useProxy { host, _, body ->
            when {
                host != "api.mainnet-beta.solana.com" -> null
                "getBalance" in body -> 200 to """{"jsonrpc":"2.0","result":{"context":{"slot":1},"value":2000000000},"id":1}"""
                "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA" in body -> 200 to fixture("sol-handwritten-tokens-priced.json")
                "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb" in body -> 200 to fixture("sol-handwritten-token2022.json")
                else -> null
            }
        }
        val prices = mutableSetOf<String>()
        CryptoSources.priceSource = PriceSource { s -> prices += s; mapOf("SOL" to "100", "USDC" to "0.9").filterKeys { it in s } }
        app.repo.replaceAll(AppData(accounts = listOf(solWallet(3)), mainCurrency = "EUR"))
        assertEquals(1, WalletRefresh.refresh(app.repo))
        assertEquals(setOf("SOL", "USDC"), prices)
        val h = app.repo.data.value.holdings.filter { it.accountId == 3L }
        assertEquals(setOf("SOL", "USDC", "wSOL"), h.filter { it.priceEur != null }.map { it.symbol }.toSet())
        assertEquals(5, h.size) // SOL, USDC, wSOL, the pump token, the Token-2022 one
        assertEquals("2", h.single { it.symbol == "SOL" && it.contract == null }.amount)
        // 2 SOL + 3 wSOL at 100, 1000.5 USDC at 0.9
        assertEquals(500_00L + 900_45L, app.repo.data.value.walletValue(3))
        assertTrue(asked.toString(), asked.all { it.startsWith("api.mainnet-beta.solana.com POST / ") })
    }

    @Test
    fun busyPrimaryFallsBackToPublicnodeForSol() {
        useProxy { host, _, body ->
            when {
                host == "api.mainnet-beta.solana.com" && "getBalance" in body -> 429 to """{"jsonrpc":"2.0","error":{"code":429,"message":"Too many requests"},"id":1}"""
                host == "solana-rpc.publicnode.com" && "getBalance" in body -> 200 to fixture("sol-publicnode-getBalance.json")
                host == "api.mainnet-beta.solana.com" && "Tokenkeg" in body -> 200 to fixture("sol-mainnet-getTokenAccountsByOwner.json")
                host == "api.mainnet-beta.solana.com" && "Tokenz" in body -> 200 to fixture("sol-handwritten-token2022.json")
                else -> null
            }
        }
        val got = Solana.source.fetch(binance)
        assertEquals("9300003.431681669", got.single { it.symbol == "SOL" && it.contract == null }.amount)
        assertEquals(6, got.size)
        assertTrue(asked.toString(), asked.none { it.startsWith("solana-rpc.publicnode.com") && "getTokenAccountsByOwner" in it })
        assertTrue(asked.toString(), asked.any { binance in it && "\"jsonrpc\":\"2.0\"" in it && "jsonParsed" in it })
    }

    @Test
    fun failingTokenCallFailsTheWalletAndKeepsLastHoldings() = runBlocking {
        useProxy { host, _, body ->
            when {
                "getBalance" in body -> 200 to fixture("sol-mainnet-getBalance.json")
                host == "api.mainnet-beta.solana.com" && "Tokenkeg" in body -> 200 to fixture("sol-mainnet-getTokenAccountsByOwner.json")
                else -> 429 to "" // Token-2022 call busy, and publicnode is never asked for tokens
            }
        }
        assertTrue(runCatching { Solana.source.fetch(binance) }.isFailure)
        // the refresh keeps what the wallet had
        CryptoSources.priceSource = PriceSource { emptyMap() }
        CryptoSources.walletSource = { WalletSource { listOf(AssetAmount("SOL", "Solana", "7")) } }
        app.repo.replaceAll(AppData(accounts = listOf(solWallet(4)), mainCurrency = "EUR"))
        WalletRefresh.refresh(app.repo)
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        WalletRefresh.lastRun = 0
        WalletRefresh.refresh(app.repo)
        assertEquals("7", app.repo.data.value.holdings.single { it.accountId == 4L }.amount)
    }

    @Test
    fun solanaIsWiredAndOrbotMissingEndsAtOnce() {
        assertTrue(CryptoSources.defaultWalletSource(Chain.SOLANA) === Solana.source)
        RatesOnline.socksPort = ServerSocket(0).use { it.localPort }
        val e = runCatching { Solana.source.fetch(binance) }.exceptionOrNull()
        assertTrue("$e", e is RatesOnline.TorUnavailable)
    }

    // ------------------------------------------------------------ fake SOCKS5 proxy (as EthWalletTest's, with a status)

    private fun useProxy(reply: (host: String, line: String, body: String) -> Pair<Int, String>?) {
        val server = ServerSocket(0)
        proxy = server
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { s.use { serve(it, reply) } }
            }
        }
        RatesOnline.socksPort = server.localPort
        RatesOnline.openTls = { sock, _ -> sock }
    }

    private fun serve(s: Socket, reply: (String, String, String) -> Pair<Int, String>?) {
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
        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        val req = StringBuilder()
        while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
        val length = Regex("(?i)content-length: *(\\d+)").find(req)?.groupValues?.get(1)?.toInt() ?: 0
        val body = String(i.readNBytes(length))
        val line = req.lineSequence().first()
        asked += "$host $line $body"
        val (status, text) = reply(host, line, body) ?: (500 to "")
        val bytes = text.toByteArray()
        o.write("HTTP/1.1 $status X\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray() + bytes)
        o.flush()
    }
}

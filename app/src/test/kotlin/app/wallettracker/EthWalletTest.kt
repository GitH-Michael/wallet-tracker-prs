package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.Ethereum
import app.wallettracker.data.PriceSource
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.domain.EthAddress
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

/** Ticket #17: Ethereum wallets, their tokens, the spam filter, the fallback, and Tor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EthWalletTest {
    private lateinit var app: WalletApp
    private val vitalik = "0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe"
    private val usdc = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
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
    fun ethAddressNeeds0xAnd40Hex() {
        assertTrue(EthAddress.isValid(vitalik))
        assertTrue(EthAddress.isValid(vitalik.lowercase()))
        assertFalse(EthAddress.isValid(vitalik.dropLast(1)))
        assertFalse(EthAddress.isValid(vitalik.drop(2)))
        assertFalse(EthAddress.isValid(vitalik.dropLast(1) + "g"))
        assertFalse(EthAddress.isValid("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"))
    }

    // ------------------------------------------------------------ parsing the recorded replies

    @Test
    fun blockscoutTokensArePricedOnlyByKnownContract() {
        val got = Ethereum.parseBlockscoutTokens(fixture("eth-blockscout-token-balances.json"))
        val weth = got.single { it.symbol == "WETH" }
        assertEquals("214.140968121599991968", weth.amount)
        assertEquals("ETH", weth.priceKey)
        assertEquals("1136.601177", got.single { it.symbol == "USDC" }.amount)
        assertEquals("USDC", got.single { it.symbol == "USDC" }.priceKey)
        assertEquals("1083.644119", got.single { it.symbol == "USDT" }.amount)
        // BNB, OMG and the FOXE spam token are kept, but nothing will price them.
        for (s in listOf("BNB", "OMG", "FOXE")) assertNull(s, got.single { it.symbol == s }.priceKey)
        assertEquals("1777819000000.1777819", got.single { it.symbol == "FOXE" }.amount)
    }

    @Test
    fun fakeTokenWithAKnownSymbolGetsNoPrice() {
        val json = """[{"token":{"address_hash":"0x1111111111111111111111111111111111111111","decimals":"6","name":"USD Coin","symbol":"USDC","type":"ERC-20"},"value":"5000000"},
            {"token":{"address_hash":"0x2222222222222222222222222222222222222222","decimals":null,"name":"Odd","symbol":"ODD","type":"ERC-20"},"value":"7"},
            {"token":{"address_hash":"0x3333333333333333333333333333333333333333","decimals":"0","name":"Nft","symbol":"NFT","type":"ERC-721"},"value":"1"}]"""
        val got = Ethereum.parseBlockscoutTokens(json)
        assertEquals("5", got.single { it.symbol == "USDC" }.amount)
        assertNull(got.single { it.symbol == "USDC" }.priceKey)
        assertFalse("bad decimals and NFTs are left out", got.any { it.symbol == "ODD" || it.symbol == "NFT" })
    }

    @Test
    fun parsesRpcAndBlockscoutBalances() {
        assertEquals("4774.551794456062094343", Ethereum.weiToEth(CryptoSources.rpcResult(fixture("eth-publicnode-getBalance.json")) as String))
        assertEquals("4774.551794456062094343", Ethereum.parseBlockscoutCoin(fixture("eth-blockscout-address.json")))
        assertEquals("0x43bf2859".removePrefix("0x").toBigInteger(16), CryptoSources.rpcQuantity(CryptoSources.rpcResult(fixture("eth-publicnode-balanceOf-usdc.json")) as String))
        val err = runCatching { CryptoSources.rpcResult("""{"jsonrpc":"2.0","id":1,"error":{"code":-32000,"message":"busy"}}""") }.exceptionOrNull()
        assertTrue("$err", err is IllegalArgumentException)
    }

    // ------------------------------------------------------------ refresh and counting

    private fun ethWallet(id: Long) = Account(
        id = id, name = "Eth", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.ETHEREUM, watchKey = vitalik,
    )

    @Test
    fun spamIsKeptButNotCounted() = runBlocking {
        val asked = mutableSetOf<String>()
        CryptoSources.walletSource = { WalletSource { Ethereum.parseBlockscoutTokens(fixture("eth-blockscout-token-balances.json")) + AssetAmount("ETH", "Ether", "2", priceKey = "ETH") } }
        CryptoSources.priceSource = PriceSource { s -> asked += s; mapOf("ETH" to "1000", "USDC" to "1", "USDT" to "1", "FOXE" to "99", "BNB" to "500").filterKeys { it in s } }
        app.repo.replaceAll(AppData(accounts = listOf(ethWallet(2)), mainCurrency = "EUR"))
        assertEquals(1, WalletRefresh.refresh(app.repo))
        assertEquals(setOf("ETH", "USDC", "USDT"), asked)
        val d = app.repo.data.value
        assertEquals(7, d.holdings.count { it.accountId == 2L })
        assertNull(d.holdings.single { it.symbol == "FOXE" }.priceEur)
        // 2 ETH + 214.14… WETH at 1000, 1136.60 USDC, 1083.64 USDT
        val cents = (2_000_00L + 214_140_97L + 1_136_60L + 1_083_64L)
        assertTrue("${d.walletValue(2)} vs $cents", kotlin.math.abs(d.walletValue(2) - cents) <= 2)
    }

    // ------------------------------------------------------------ through Tor, primary and fallback

    /** SOCKS5 with a login; answers by host and request through [reply] (null = HTTP 500). */
    private fun startProxy(reply: (host: String, line: String, body: String) -> String?): Int {
        val server = ServerSocket(0)
        proxy = server
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { s.use { serve(it, reply) } }
            }
        }
        return server.localPort
    }

    private fun serve(s: Socket, reply: (String, String, String) -> String?) {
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
        val r = reply(host, line, body)
        val bytes = (r ?: "").toByteArray()
        o.write("HTTP/1.1 ${if (r == null) "500 Oops" else "200 OK"}\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray() + bytes)
        o.flush()
    }

    private fun useProxy(reply: (String, String, String) -> String?) {
        RatesOnline.socksPort = startProxy(reply)
        RatesOnline.openTls = { sock, _ -> sock }
    }

    @Test
    fun primaryUsesPublicnodeForEthAndBlockscoutForTokens() {
        useProxy { host, line, body ->
            when {
                host == "eth.blockscout.com" && line.startsWith("GET /api/v2/addresses/$vitalik/token-balances ") -> fixture("eth-blockscout-token-balances.json")
                host == "ethereum-rpc.publicnode.com" && line.startsWith("POST / ") && "eth_getBalance" in body -> fixture("eth-publicnode-getBalance.json")
                else -> null
            }
        }
        val got = Ethereum.source.fetch(vitalik)
        assertEquals("4774.551794456062094343", got.single { it.symbol == "ETH" }.amount)
        assertEquals(7, got.size)
        assertTrue(asked.toString(), asked.all { it.startsWith("eth.blockscout.com ") || it.startsWith("ethereum-rpc.publicnode.com ") })
        assertTrue(asked.toString(), asked.any { vitalik in it && "eth_getBalance" in it && "\"jsonrpc\":\"2.0\"" in it })
    }

    @Test
    fun publicnodeTokenListIsTheFallbackWhenBlockscoutFails() {
        useProxy { host, _, body ->
            when {
                host != "ethereum-rpc.publicnode.com" -> null
                "eth_getBalance" in body -> fixture("eth-publicnode-getBalance.json")
                "eth_call" in body && usdc.lowercase().removePrefix("0x") in body.lowercase() &&
                    vitalik.lowercase().removePrefix("0x") in body.lowercase() -> fixture("eth-publicnode-balanceOf-usdc.json")
                "eth_call" in body -> """{"jsonrpc":"2.0","id":1,"result":"0x0"}"""
                else -> null
            }
        }
        val got = Ethereum.source.fetch(vitalik)
        assertEquals(listOf("ETH", "USDC"), got.map { it.symbol })
        assertEquals("1136.601177", got[1].amount)
        assertEquals(usdc, got[1].contract)
        assertTrue(asked.any { it.startsWith("eth.blockscout.com ") })
    }

    @Test
    fun anyPartFailingFailsTheWallet() {
        useProxy { host, _, _ -> if (host == "eth.blockscout.com") fixture("eth-blockscout-token-balances.json") else null }
        // publicnode down: ETH from Blockscout's address call is the last resort, which this proxy can't answer.
        assertTrue(runCatching { Ethereum.source.fetch(vitalik) }.isFailure)
    }

    @Test
    fun ethereumIsWiredAndOrbotMissingEndsAtOnce() {
        assertTrue(CryptoSources.defaultWalletSource(Chain.ETHEREUM) === Ethereum.source)
        RatesOnline.socksPort = ServerSocket(0).use { it.localPort }
        val e = runCatching { Ethereum.source.fetch(vitalik) }.exceptionOrNull()
        assertTrue("$e", e is RatesOnline.TorUnavailable)
    }
}

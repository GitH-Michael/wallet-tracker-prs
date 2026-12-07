package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.RatesFrequency
import app.wallettracker.data.RatesOnline
import app.wallettracker.ui.AppViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

/**
 * Exchange rates always go through Orbot's SOCKS port (spec #4, ticket #8): the "Update online"
 * button and the scheduled update, against a fake local SOCKS5 proxy (TLS left out: the proxy
 * answers plain HTTP), and the Orbot message when nothing listens on the port.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RatesTorTest {
    private lateinit var app: WalletApp
    private val ecbXml = """<Cube><Cube time='2026-11-26'><Cube currency='USD' rate='1.08'/><Cube currency='BRL' rate='6.2'/></Cube></Cube>"""
    private val askedFor: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var proxy: ServerSocket? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val data = AppData(
            accounts = listOf(
                Account(id = 1, name = "Banca", currency = "EUR", startBalance = 0, color = 0),
                Account(id = 2, name = "Nubank", currency = "BRL", startBalance = 0, color = 0),
            ),
            mainCurrency = "EUR",
        )
        runBlocking { app.repo.replaceAll(data) }
        app.prefs.setOnboarded(true)
        RatesOnline.openTls = { s, _ -> s }
    }

    @After
    fun tearDown() {
        proxy?.close()
        RatesOnline.socksPort = 9050
        RatesOnline.openTls = RatesOnline.defaultTls
    }

    /** A SOCKS5 proxy that records each site name asked for and answers every request with the ECB file. */
    private fun startProxy(): Int {
        val server = ServerSocket(0)
        proxy = server
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { s.use { serve(it) } }
            }
        }
        return server.localPort
    }

    private fun serve(s: Socket) {
        val i = s.getInputStream()
        val o = s.getOutputStream()
        i.readNBytes(3); o.write(byteArrayOf(5, 0))
        val head = i.readNBytes(5)
        askedFor += String(i.readNBytes(head[4].toInt()))
        i.readNBytes(2)
        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        val req = StringBuilder()
        while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
        val body = ecbXml.toByteArray()
        o.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body)
        o.flush()
    }

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun updateOnlineWithoutOrbotShowsTheOrbotMessage() = runBlocking {
        RatesOnline.socksPort = freePort() // nothing listens there
        val vm = AppViewModel(app)
        val res = vm.updateRatesOnline(listOf("BRL"))
        assertNull(res)
        assertTrue("the Orbot message, not the plain offline one", vm.ratesTorFailed)
        assertNull(app.repo.data.value.rates["BRL"])
    }

    @Test
    fun updateOnlineGoesThroughTheSocksPort() = runBlocking {
        RatesOnline.socksPort = startProxy()
        val vm = AppViewModel(app)
        val res = vm.updateRatesOnline(listOf("BRL"))
        assertEquals("2026-11-26", res?.day)
        val d = withTimeout(30_000) { app.repo.data.first { it.rates["BRL"] != null } }
        assertEquals(6.2, d.rates["BRL"]!!.perMain, 1e-9)
        assertEquals(listOf("www.ecb.europa.eu"), askedFor.toList())
    }

    @Test
    fun scheduledUpdateGoesThroughTheSocksPort() = runBlocking {
        RatesOnline.socksPort = startProxy()
        app.prefs.setRatesAuto(RatesFrequency.DAILY)
        app.prefs.setLastRatesOnline(0)
        val vm = AppViewModel(app)
        vm.onAppStart()
        val d = withTimeout(30_000) { app.repo.data.first { it.rates["BRL"] != null } }
        assertEquals(6.2, d.rates["BRL"]!!.perMain, 1e-9)
        assertTrue(askedFor.all { it == "www.ecb.europa.eu" } && askedFor.isNotEmpty())
    }
}

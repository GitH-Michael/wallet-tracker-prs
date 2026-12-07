package app.wallettracker

import app.wallettracker.data.AddressStats
import app.wallettracker.data.BtcXpubSource
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.RatesOnline
import app.wallettracker.domain.BtcXpub
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread

/** Ticket #16: an xpub's addresses, the gap limit, the sum, and the key never leaving the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BtcXpubSourceTest {
    private val zpub = "zpub6rFR7y4Q2AijBEqTUquhVz398htDFrtymD9xYYfG1m4wAcvPhXNfE3EfH1r1ADqtfSdVCToUG868RvUUkgDKf31mGDtKsAYz2oz2AGutZYs"
    private val key = BtcXpub.parse(zpub)!!
    private var proxy: ServerSocket? = null

    @After
    fun tearDown() {
        proxy?.close()
        RatesOnline.socksPort = 9050
        RatesOnline.openTls = RatesOnline.defaultTls
    }

    @Test
    fun stopsAfterTwentyUnusedAndSumsTheUsed() {
        val used = (0..1).flatMap { c -> key.addresses(c).take(5).toList() }.toSet()
        val asked = mutableListOf<String>()
        val got = BtcXpubSource.fetch(key) { a ->
            asked += a
            if (a in used) AddressStats(1_000_000, true) else AddressStats(0, false)
        }
        assertEquals(listOf("0.1"), got.map { it.amount }) // 10 used addresses × 0.01 BTC
        assertEquals(key.addresses(0).take(25).toList() + key.addresses(1).take(25).toList(), asked)
    }

    @Test
    fun spentAddressCountsAsUsed() {
        val s = BtcXpubSource.parseStats(
            """{"chain_stats":{"funded_txo_sum":500,"spent_txo_sum":500,"tx_count":2},"mempool_stats":{"funded_txo_sum":0,"spent_txo_sum":0,"tx_count":0}}"""
        )
        assertEquals(AddressStats(0, true), s)
        assertEquals(AddressStats(7, true), BtcXpubSource.parseStats(
            """{"chain_stats":{"funded_txo_sum":0,"spent_txo_sum":0,"tx_count":0},"mempool_stats":{"funded_txo_sum":7,"spent_txo_sum":0,"tx_count":1}}"""
        ))
    }

    @Test
    fun aFailedAddressFailsTheWholeFetch() {
        val first = key.addresses(1).first()
        val e = runCatching { BtcXpubSource.fetch(key) { a -> if (a == first) error("timeout") else AddressStats(5, false) } }.exceptionOrNull()
        assertTrue("$e", e is IllegalStateException)
    }

    // ------------------------------------------------------------ through Tor

    private val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** SOCKS5 with a login; records the target host and the whole request; every address is empty and unused. */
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
        i.readNBytes(3)
        o.write(byteArrayOf(5, 2))
        i.readNBytes(1)
        val user = String(i.readNBytes(i.read()))
        val pass = String(i.readNBytes(i.read()))
        o.write(byteArrayOf(1, 0))
        val head = i.readNBytes(5)
        val host = String(i.readNBytes(head[4].toInt()))
        i.readNBytes(2)
        o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        val req = StringBuilder()
        while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
        requests += "$user $pass $host $req"
        val body = """{"chain_stats":{"funded_txo_sum":0,"spent_txo_sum":0,"tx_count":0},"mempool_stats":{"funded_txo_sum":0,"spent_txo_sum":0,"tx_count":0}}""".toByteArray()
        o.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body)
        o.flush()
    }

    @Test
    fun theKeyNeverLeavesThePhone() {
        RatesOnline.socksPort = startProxy()
        RatesOnline.openTls = { sock, _ -> sock }
        for (k in listOf(
            zpub,
            "ypub6Ww3ibxVfGzLrAH1PNcjyAWenMTbbAosGNB6VvmSEgytSER9azLDWCxoJwW7Ke7icmizBMXrzBx9979FfaHxHcrArf3zbeJJJUZPf663zsP",
            "xpub6BosfCnifzxcFwrSzQiqu2DBVTshkCXacvNsWGYJVVhhawA7d4R5WSWGFNbi8Aw6ZRc1brxMyWMzG3DSSSSoekkudhUd9yLb6qx39T9nMdj",
        )) {
            requests.clear()
            assertEquals("0", CryptoSources.bitcoin.fetch(k).single().amount)
            val expected = BtcXpub.parse(k)!!.let { x -> x.addresses(0).take(20).toList() + x.addresses(1).take(20).toList() }
            assertEquals(40, requests.size)
            assertEquals(expected, requests.map { it.substringAfter("GET /api/address/").substringBefore(" HTTP") })
            assertFalse(requests.any { k in it || k.substring(4, 40) in it })
        }
    }
}

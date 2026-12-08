package app.wallettracker.data

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * The app's only internet use (the user's choice): official public exchange-rate files.
 *  - European Central Bank: ~30 currencies, every working day.
 *  - United Nations Treasury ("operational rates of exchange"): almost every currency in the
 *    world, set once or twice a month. Only downloaded when a currency the ECB lacks is needed.
 * Both are plain public files: no account, no key, no cookies, a generic browser name, nothing
 * about the user or the app is sent. With [viaTor], the download goes through Tor (the Orbot app
 * on the phone), so neither the sites nor the internet provider can tell this phone fetched them;
 * even the site names are looked up by Tor, not by the phone.
 */
object RatesOnline {
    private const val ECB_URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
    private const val UN_URL = "https://treasury.un.org/operationalrates/xsql2XML.php"
    /** Orbot's local Tor entrance (SOCKS5) on the phone itself. */
    private const val TOR_PORT = 9050
    /** A generic browser name: nothing about the app or the phone model. */
    private const val USER_AGENT = "Mozilla/5.0"

    /** The ECB's rate day (yyyy-MM-dd) and units of each currency per 1 EUR (EUR itself = 1). */
    data class EcbRates(val day: String, val perEur: Map<String, Double>)

    /** The UN's rate day (yyyy-MM-dd) and units of each currency per 1 USD (USD itself = 1). */
    data class UnRates(val day: String, val perUsd: Map<String, Double>)

    /** Tor was asked for but Orbot isn't answering on the phone. */
    class TorUnavailable : Exception("Tor not running")

    fun fetchEcb(viaTor: Boolean = false): EcbRates = parse(get(ECB_URL, viaTor))
    fun fetchUn(viaTor: Boolean = false): UnRates = parseUn(get(UN_URL, viaTor))

    fun parse(xml: String): EcbRates {
        val day = Regex("time=['\"](\\d{4}-\\d{2}-\\d{2})['\"]").find(xml)?.groupValues?.get(1) ?: error("no date")
        val rates = Regex("currency=['\"]([A-Z]{3})['\"]\\s+rate=['\"]([0-9.]+)['\"]").findAll(xml)
            .associate { it.groupValues[1] to it.groupValues[2].toDouble() }
        require(rates.isNotEmpty()) { "no rates" }
        return EcbRates(day, rates + ("EUR" to 1.0))
    }

    /** The UN file: one <UN_OPERATIONAL_RATES> record per country (several share a currency). */
    fun parseUn(xml: String): UnRates {
        val out = LinkedHashMap<String, Double>()
        var day: String? = null
        val dates = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        Regex("<UN_OPERATIONAL_RATES>(.*?)</UN_OPERATIONAL_RATES>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
            val rec = m.groupValues[1]
            fun field(name: String) = Regex("<$name>\\s*(.*?)\\s*</$name>", RegexOption.DOT_MATCHES_ALL).find(rec)?.groupValues?.get(1)
            val code = field("f_curr_code")?.takeIf { it.matches(Regex("[A-Z]{3}")) } ?: return@forEach
            val rate = field("rate")?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@forEach
            if (code !in out) out[code] = rate
            if (day == null) day = field("eff_date")?.let { d -> runCatching { LocalDate.parse(d, dates).toString() }.getOrNull() }
        }
        require(out.isNotEmpty()) { "no rates" }
        return UnRates(day ?: LocalDate.now().toString(), out + ("USD" to 1.0))
    }

    /**
     * One table of "units per 1 EUR": the ECB's rates first; currencies only the UN has are added
     * through the US dollar (UN units per USD × the ECB's USD per EUR), so both fit together.
     * Without the ECB, the UN alone is used (through its own euro rate).
     */
    fun combine(ecb: EcbRates?, un: UnRates?): Map<String, Double> {
        val out = HashMap<String, Double>()
        if (ecb != null) out.putAll(ecb.perEur)
        if (un != null) {
            val usdPerEur = ecb?.perEur?.get("USD") ?: un.perUsd["EUR"]?.let { 1.0 / it }
            if (usdPerEur != null) for ((c, perUsd) in un.perUsd) if (c !in out) out[c] = perUsd * usdPerEur
        }
        return out
    }

    /** The app's rate for [currency]: units of it per 1 [main]. Null if neither is in the table. */
    fun perMain(perEur: Map<String, Double>, main: String, currency: String): Double? {
        val m = perEur[main] ?: return null
        val c = perEur[currency] ?: return null
        return c / m
    }

    fun perMain(r: EcbRates, main: String, currency: String): Double? = perMain(r.perEur, main, currency)

    // ------------------------------------------------------------------ downloading

    private fun get(url: String, viaTor: Boolean): String = if (viaTor) getViaTor(URL(url)) else getDirect(URL(url))

    private fun getDirect(url: URL): String {
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", USER_AGENT)
        try {
            require(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** HTTPS through Orbot: SOCKS5 with the site *name* (Tor resolves it), then TLS with full certificate checks. */
    internal fun getViaTor(url: URL, auth: Pair<String, String>? = null): String {
        val host = url.host
        val raw = try {
            socksConnect("127.0.0.1", TOR_PORT, host, 443, auth)
        } catch (e: ConnectException) {
            throw TorUnavailable()
        }
        raw.soTimeout = 60_000 // Tor is slower
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(raw, host, 443, true) as SSLSocket
        ssl.use {
            ssl.startHandshake()
            require(HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session)) { "certificate doesn't match $host" }
            return httpGet(ssl, host, url.file.ifEmpty { "/" })
        }
    }

    /** Opens a TCP connection to [host]:[port] through a SOCKS5 proxy, sending the name (not an address). */
    internal fun socksConnect(proxyHost: String, proxyPort: Int, host: String, port: Int, auth: Pair<String, String>? = null): Socket {
        val s = Socket()
        try {
            s.connect(InetSocketAddress(proxyHost, proxyPort), 10_000)
            s.soTimeout = 60_000
            val out = s.getOutputStream()
            val inp = s.getInputStream()
            val method: Byte = if (auth == null) 0 else 2
            out.write(byteArrayOf(5, 1, method)); out.flush()
            val hello = inp.readN(2)
            require(hello[0] == 5.toByte() && hello[1] == method) { "SOCKS refused" }
            if (auth != null) {
                val user = auth.first.toByteArray(Charsets.US_ASCII)
                val pass = auth.second.toByteArray(Charsets.US_ASCII)
                require(user.size in 1..255 && pass.size in 1..255)
                out.write(byteArrayOf(1, user.size.toByte()) + user + byteArrayOf(pass.size.toByte()) + pass); out.flush()
                require(inp.readN(2)[1] == 0.toByte()) { "SOCKS login refused" }
            }
            val name = host.toByteArray(Charsets.US_ASCII)
            require(name.size in 1..255)
            out.write(byteArrayOf(5, 1, 0, 3, name.size.toByte()) + name + byteArrayOf((port shr 8).toByte(), port.toByte())); out.flush()
            val head = inp.readN(4)
            require(head[1] == 0.toByte()) { "SOCKS connect failed (${head[1]})" }
            when (head[3].toInt()) { // skip the bound address
                1 -> inp.readN(4 + 2)
                3 -> inp.readN((inp.read() and 0xFF) + 2)
                4 -> inp.readN(16 + 2)
                else -> error("SOCKS bad reply")
            }
            return s
        } catch (e: Exception) {
            s.close()
            throw e
        }
    }

    /** Minimal HTTP/1.1 GET over an open socket: status 200 required; plain or chunked body. */
    internal fun httpGet(s: Socket, host: String, path: String): String {
        val out = s.getOutputStream()
        out.write(
            "GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: $USER_AGENT\r\nAccept: */*\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n"
                .toByteArray(Charsets.US_ASCII)
        )
        out.flush()
        val inp = BufferedInputStream(s.getInputStream())
        val status = inp.readLine()
        require(status.split(' ').getOrNull(1) == "200") { "HTTP: $status" }
        var chunked = false
        var length = -1
        while (true) {
            val line = inp.readLine()
            if (line.isEmpty()) break
            val (k, v) = line.split(':', limit = 2).let { it[0].trim().lowercase() to it.getOrElse(1) { "" }.trim() }
            if (k == "transfer-encoding" && v.contains("chunked", true)) chunked = true
            if (k == "content-length") length = v.toIntOrNull() ?: -1
        }
        val body = ByteArrayOutputStream()
        when {
            chunked -> while (true) {
                val size = inp.readLine().substringBefore(';').trim().toInt(16)
                if (size == 0) break
                body.write(inp.readN(size))
                inp.readLine() // the line end after each chunk
            }
            length >= 0 -> body.write(inp.readN(length))
            else -> inp.copyTo(body)
        }
        return body.toString(Charsets.UTF_8.name())
    }

    private fun InputStream.readN(n: Int): ByteArray {
        val b = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = read(b, off, n - off)
            require(r > 0) { "connection closed" }
            off += r
        }
        return b
    }

    private fun InputStream.readLine(): String {
        val sb = StringBuilder()
        while (true) {
            val c = read()
            require(c >= 0) { "connection closed" }
            if (c == '\n'.code) break
            if (c != '\r'.code) sb.append(c.toChar())
        }
        return sb.toString()
    }
}

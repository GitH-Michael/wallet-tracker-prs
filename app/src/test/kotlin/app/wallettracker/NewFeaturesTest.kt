package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Frequency
import app.wallettracker.data.Goal
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.Recurring
import app.wallettracker.data.Reminders
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread

/** Savings goals, reminders, UN rates and the Tor download path. */
class NewFeaturesTest {
    private val bank = Account(id = 1, name = "Banca", currency = "EUR", startBalance = 50_000, color = 0)
    private val today = LocalDate.of(2026, 11, 18)

    // ---------------------------------------------------------------- savings goals

    @Test
    fun goalByHandAndPerMonth() {
        val g = Goal(id = 1, name = "Cuffie", target = 30_000, currency = "EUR", saved = 12_000, color = 0,
            deadline = today.plusMonths(3).toEpochDay())
        val p = Calc.goalProgress(AppData(accounts = listOf(bank)), g, today = today)
        assertEquals(12_000, p.saved)
        assertEquals(18_000, p.left)
        assertEquals(0.4f, p.fraction, 0.001f)
        assertEquals(3L, p.monthsLeft)
        assertEquals(6_000L, p.perMonth) // 180 € over 3 months
        assertFalse(p.late)
    }

    @Test
    fun goalFollowsAccountBalanceAndCanBeReachedOrLate() {
        val spent = Txn(id = 1, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 10_000, accountId = 1)
        val d = AppData(accounts = listOf(bank), transactions = listOf(spent))
        val linked = Goal(id = 1, name = "Viaggio", target = 30_000, currency = "EUR", accountId = 1, color = 0)
        assertEquals(40_000, Calc.goalProgress(d, linked, today = today).saved) // 500 − 100
        assertEquals(1f, Calc.goalProgress(d, linked, today = today).fraction, 0f)
        assertEquals(0, Calc.goalProgress(d, linked, today = today).left)
        val late = Goal(id = 2, name = "Bici", target = 90_000, currency = "EUR", saved = 1_000, color = 0, deadline = today.minusDays(1).toEpochDay())
        assertTrue(Calc.goalProgress(d, late, today = today).late)
        // Linked account deleted: falls back to the amount counted by hand.
        assertEquals(500, Calc.goalProgress(AppData(), linked.copy(saved = 500), today = today).saved)
    }

    @Test
    fun goalsSurviveBackup() {
        val g = Goal(id = 7, name = "Cuffie", target = 30_000, currency = "EUR", saved = 5_000, accountId = 1, deadline = 20_800, color = 123, sort = 2, createdAt = 99)
        val back = Backup.import(Backup.export(AppData(accounts = listOf(bank), goals = listOf(g), loaded = true)))
        assertEquals(listOf(g), back.goals)
    }

    // ---------------------------------------------------------------- places

    private fun placed(id: Long, place: String, cat: Long? = null, sub: Long? = null, daysAgo: Int = 0) =
        Txn(id = id, kind = TxKind.EXPENSE, date = today.toEpochDay() - daysAgo, amount = 1_000, accountId = 1, categoryId = cat, subcategoryId = sub, place = place)

    @Test
    fun placeSuggestionsArePatientAndSmart() {
        val d = AppData(
            accounts = listOf(bank),
            transactions = listOf(
                placed(1, "Lidl Centro", cat = 5), placed(2, "Lidl Centro", cat = 5), placed(3, "lidl centro", cat = 5),
                placed(4, "Osteria del Ponte, Città", cat = 9, sub = 90), placed(5, "Pizzeria Da Michele", cat = 2),
                placed(6, "Café Açúcar", cat = 5), placed(7, "Amazon"),
            ),
        )
        fun s(q: String, cat: Long? = null, sub: Long? = null) = app.wallettracker.domain.Suggest.places(d, q, cat, sub)
        assertTrue("nothing after 1 letter", s("l").isEmpty())
        assertTrue("nothing after 2 letters", s("li").isEmpty())
        assertEquals(listOf("Lidl Centro"), s("lid")) // one entry for the three spellings, newest spelling kept
        assertEquals(listOf("Osteria del Ponte, Città"), s("citta")) // accents don't matter, matches a word inside
        assertEquals(listOf("Café Açúcar"), s("acu"))
        assertTrue("typed in full: nothing to suggest", s("amazon").isEmpty())
        // A word inside the name matches too ("piz" → the pizzeria).
        assertEquals("Pizzeria Da Michele", s("piz").first())
        val both = app.wallettracker.domain.Suggest.places(d, "a d", null, null) // nothing sensible: no crash
        assertTrue(both.size <= 4)
    }

    @Test
    fun searchAndBackupKeepThePlace() {
        val t = placed(1, "Trattoria da Mario")
        assertTrue(app.wallettracker.domain.TxFilter(query = "trattoria").matches(t, { "" }, { "" }))
        val back = Backup.import(Backup.export(AppData(accounts = listOf(bank), transactions = listOf(t), loaded = true)))
        assertEquals("Trattoria da Mario", back.transactions.single().place)
    }

    // ---------------------------------------------------------------- translations

    @Test
    fun translatorRecognisesTheLanguage() {
        val t = app.wallettracker.domain.Translate
        assertEquals("it", t.detect("Bevande nei club"))
        assertEquals("it", t.detect("Riparazioni urgenti"))
        assertEquals("en", t.detect("Drinks in clubs"))
        assertEquals("en", t.detect("Urgent repairs"))
        assertNull("a brand alone: can't tell", t.detect("Uber"))
    }

    @Test
    fun translatorTranslatesLabels() {
        val t = app.wallettracker.domain.Translate
        assertEquals("Club tickets", t.translate("Biglietti di club", "it", "en"))
        assertEquals("Urgent repairs", t.translate("Riparazioni urgenti", "it", "en"))
        assertEquals("Riparazioni urgenti", t.translate("Urgent repairs", "en", "it"))
        assertEquals("Biglietti di club", t.translate("Club tickets", "en", "it"))
        assertEquals("Drink in club/eventi", t.translate("Drinks in Clubs/Events", "en", "it"))
        assertEquals("Groceries While Travelling", t.translate("Supermercato In Viaggio", "it", "en"))
        assertEquals("Pharmacy", t.translate("Farmacia", "it", "en"))
        assertEquals("Spotify", t.translate("Spotify", "en", "it")) // unknown names stay as typed
        assertEquals("Bar / Restaurant", t.translate("Bar / Ristorante", "it", "en"))
        // App in English, name typed in Italian: recognised as Italian, English made from it.
        assertEquals(mapOf("it" to "Bevande nei club", "en" to "Drinks in clubs"), t.namesFor("Bevande nei club", "en"))
        // App in Italian, name typed in English: the Italian one is the translation.
        assertEquals("Drink nei club", t.namesFor("Drinks in clubs", "it")["it"])
    }

    @Test
    fun builtInSubcategoriesHaveBothLanguages() {
        app.wallettracker.data.Defaults.subcategories.values.flatten().forEach { s ->
            assertTrue("${s.name} has an English name", s.en.isNotBlank())
        }
        val treno = app.wallettracker.data.Defaults.subcategories.getValue("transport").first { it.name == "Treno" }
        assertEquals("Train", treno.names["en"])
    }

    // ---------------------------------------------------------------- linked fees and platforms

    @Test
    fun linkedFeeCountsAsFeesInCharts() {
        val buy = Txn(id = 1, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 799, accountId = 1, categoryId = 5)
        val fee = Txn(id = 2, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 8, accountId = 1, linkedTo = 1, link = app.wallettracker.data.LinkKind.FEE)
        val cat = app.wallettracker.data.Category(id = 5, kind = app.wallettracker.data.CategoryKind.EXPENSE, key = "food", icon = "x", color = 0)
        val d = AppData(accounts = listOf(bank), categories = listOf(cat), transactions = listOf(fee, buy))
        val by = Calc.spendingByCategory(d, app.wallettracker.domain.Period(app.wallettracker.domain.PeriodType.ALL)).toMap()
        assertEquals(8L, by[app.wallettracker.domain.FEES_ID])
        assertEquals(799L, by[5L])
        assertEquals(listOf(fee), d.linkedTo[1L])
    }

    @Test
    fun platformFoundInBankDescription() {
        val ps = listOf(app.wallettracker.data.Platform(1, "PayPal"), app.wallettracker.data.Platform(2, "Wise"))
        assertEquals(1L, app.wallettracker.domain.ImportPlanner.platformIn("PAYPAL *UBER BR Luxembourg", ps))
        assertEquals(2L, app.wallettracker.domain.ImportPlanner.platformIn("Wise Europe SA", ps))
        assertNull(app.wallettracker.domain.ImportPlanner.platformIn("WISER SRL", ps)) // whole words only
        assertNull(app.wallettracker.domain.ImportPlanner.platformIn("LIDL CENTRO", ps))
    }

    @Test
    fun backupKeepsNamesLinksAndPlatforms() {
        val sub = app.wallettracker.data.Subcategory(9, 5, "Bevande nei club", names = mapOf("it" to "Bevande nei club", "en" to "Drinks in clubs"))
        val cat = app.wallettracker.data.Category(id = 5, kind = app.wallettracker.data.CategoryKind.EXPENSE, name = "Uscite", icon = "x", color = 0, names = mapOf("it" to "Uscite", "en" to "Outings"))
        val buy = Txn(id = 1, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 799, accountId = 1, categoryId = 5, subcategoryId = 9, viaId = 3)
        val fee = Txn(id = 2, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 8, accountId = 1, linkedTo = 1, link = app.wallettracker.data.LinkKind.FEE)
        val d = AppData(accounts = listOf(bank), categories = listOf(cat), subcategories = listOf(sub), transactions = listOf(fee, buy),
            platforms = listOf(app.wallettracker.data.Platform(3, "PayPal")), loaded = true)
        val back = Backup.import(Backup.export(d))
        assertEquals(sub, back.subcategories.single())
        assertEquals(cat, back.categories.single())
        assertEquals(d.platforms, back.platforms)
        assertEquals(d.transactions.toSet(), back.transactions.toSet())
    }

    // ---------------------------------------------------------------- credits and debts

    private val brl = Account(id = 2, name = "Conto estero", currency = "BRL", color = 0)
    private val anna = app.wallettracker.data.Person(1, "Anna")

    @Test
    fun repaymentEntriesCloseTheDebt() {
        val debt = app.wallettracker.data.Debt(10, 1, app.wallettracker.data.DebtDirection.OWED_TO_ME, 9_000, "BRL", dueDate = today.minusDays(1).toEpochDay())
        fun repay(id: Long, cents: Long) = Txn(id = id, kind = TxKind.INCOME, date = today.toEpochDay(), amount = cents, accountId = 2, debtId = 10)
        val none = AppData(accounts = listOf(bank, brl), people = listOf(anna), debts = listOf(debt))
        assertEquals(9_000, none.debtRemaining(debt))
        assertEquals(listOf(debt), none.openDebts)
        assertEquals(listOf(debt), Reminders.overdueDebts(none, today)) // due yesterday, not repaid
        val half = none.copy(transactions = listOf(repay(1, 3_000)))
        assertEquals(6_000, half.debtRemaining(debt)) // partly repaid: still open
        assertEquals(1, half.openDebts.size)
        val full = none.copy(transactions = listOf(repay(1, 3_000), repay(2, 6_000)))
        assertEquals(0, full.debtRemaining(debt))
        assertTrue("fully repaid: leaves the list", full.openDebts.isEmpty())
        assertTrue(Reminders.overdueDebts(full, today).isEmpty())
        // Settled by hand also leaves the list; deleting the repayment (no entries) reopens it.
        assertTrue(none.copy(debts = listOf(debt.copy(closed = true))).openDebts.isEmpty())
        assertEquals(1, full.copy(transactions = emptyList()).openDebts.size)
    }

    @Test
    fun backupKeepsPeopleAndDebts() {
        val debt = app.wallettracker.data.Debt(10, 1, app.wallettracker.data.DebtDirection.I_OWE, 2_000, "EUR", "Cena", today.toEpochDay(), null, 5, false)
        val pay = Txn(id = 1, kind = TxKind.EXPENSE, date = today.toEpochDay(), amount = 2_000, accountId = 1, debtId = 10)
        val person = anna.copy(phone = "+39 333 1234567", email = "c@example.org", createdAt = 7)
        val back = Backup.import(Backup.export(AppData(accounts = listOf(bank), people = listOf(person), debts = listOf(debt), transactions = listOf(pay), loaded = true)))
        assertEquals(listOf(person), back.people)
        assertEquals(listOf(debt), back.debts)
        assertEquals(10L, back.transactions.single().debtId)
    }

    // ---------------------------------------------------------------- category order

    @Test
    fun categoriesInTheChosenOrder() {
        data class C(val id: Long, val name: String, val uses: Int)
        val list = listOf(C(1, "Viaggi", 2), C(2, "Affitto", 9), C(3, "Ánimali", 0), C(4, "Bar", 9))
        fun s(m: app.wallettracker.data.CategorySort) = app.wallettracker.domain.CategoryOrder.sort(list, m, { it.name }, { it.id }, { it.uses }).map { it.id }
        assertEquals(listOf(2L, 4L, 1L, 3L), s(app.wallettracker.data.CategorySort.MOST_USED)) // ties: alphabetical
        assertEquals(listOf(2L, 3L, 4L, 1L), s(app.wallettracker.data.CategorySort.AZ)) // accents ignored
        assertEquals(listOf(1L, 4L, 3L, 2L), s(app.wallettracker.data.CategorySort.ZA))
        assertEquals(listOf(4L, 3L, 2L, 1L), s(app.wallettracker.data.CategorySort.NEWEST))
        assertEquals(listOf(1L, 2L, 3L, 4L), s(app.wallettracker.data.CategorySort.OLDEST))
    }

    @Test
    fun mostUsedFollowsRecentHabits() {
        val now = java.time.LocalDate.now()
        fun tx(id: Long, cat: Long, daysAgo: Long) = Txn(id = id, kind = TxKind.EXPENSE, date = now.minusDays(daysAgo).toEpochDay(), amount = 100, accountId = 1, categoryId = cat)
        // Category 1: used 5 times last year. Category 2: twice this month. Category 3: once this month, 3 times long ago.
        val d = AppData(transactions = (1L..5L).map { tx(it, 1, 300) } + listOf(tx(6, 2, 2), tx(7, 2, 5), tx(8, 3, 1)) + (9L..11L).map { tx(it, 3, 400) })
        val order = listOf(1L, 2L, 3L).sortedByDescending { d.categoryUses[it] ?: 0 }
        assertEquals(listOf(2L, 3L, 1L), order) // recent first; old habits last
    }

    // ---------------------------------------------------------------- reminders

    @Test
    fun remindersFindWhatIsDue() {
        val rent = Recurring(1, TxKind.EXPENSE, 55_000, startDate = LocalDate.of(2026, 1, 18).toEpochDay(), frequency = Frequency.MONTHLY, nextDate = 0)
        val gym = Recurring(2, TxKind.EXPENSE, 3_000, startDate = LocalDate.of(2026, 11, 19).toEpochDay(), frequency = Frequency.WEEKLY)
        val off = rent.copy(id = 3, active = false)
        val d = AppData(recurring = listOf(rent, gym, off))
        assertEquals(listOf(1L), Reminders.due(d, today, 0).map { it.id })   // rent: the 18th
        assertEquals(listOf(2L), Reminders.due(d, today, 1).map { it.id })   // gym starts tomorrow
        assertTrue(Recurrence.fallsOn(gym, LocalDate.of(2026, 11, 26)))
        assertFalse(Recurrence.fallsOn(gym, LocalDate.of(2026, 11, 12))) // before it starts
        // Monthly on the 31st falls on the last day of shorter months.
        val end = rent.copy(startDate = LocalDate.of(2026, 1, 31).toEpochDay())
        assertTrue(Recurrence.fallsOn(end, LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun reminderTimeIsTodayOrTomorrow() {
        val zone = ZoneId.of("Europe/Rome")
        val at8 = LocalDate.of(2026, 11, 18).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val at10 = LocalDate.of(2026, 11, 18).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val nineToday = LocalDate.of(2026, 11, 18).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val nineTomorrow = LocalDate.of(2026, 11, 19).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(nineToday, Reminders.nextTime(at8, 9 * 60, zone))
        assertEquals(nineTomorrow, Reminders.nextTime(at10, 9 * 60, zone))
    }

    // ---------------------------------------------------------------- exchange rates (UN + ECB)

    private val un = """
        <xs:schema/>
        <UN_OPERATIONAL_RATES><abbrv_name>Argentina</abbrv_name><name>Argentine Peso</name><f_curr_code>ARS</f_curr_code><eff_date>15 Nov 2026</eff_date><rate>1543.5</rate></UN_OPERATIONAL_RATES>
        <UN_OPERATIONAL_RATES><abbrv_name>Brazil</abbrv_name><name>Brazilian Real</name><f_curr_code>BRL</f_curr_code><eff_date>15 Nov 2026</eff_date><rate>5.6</rate></UN_OPERATIONAL_RATES>
        <UN_OPERATIONAL_RATES><abbrv_name>Austria</abbrv_name><name>Euro</name><f_curr_code>EUR</f_curr_code><eff_date>15 Nov 2026</eff_date><rate>0.9</rate></UN_OPERATIONAL_RATES>
        <UN_OPERATIONAL_RATES><abbrv_name>Belgium</abbrv_name><name>Euro</name><f_curr_code>EUR</f_curr_code><eff_date>15 Nov 2026</eff_date><rate>0.9</rate></UN_OPERATIONAL_RATES>
    """.trimIndent()

    @Test
    fun parsesTheUnFile() {
        val r = RatesOnline.parseUn(un)
        assertEquals("2026-11-15", r.day)
        assertEquals(1543.5, r.perUsd["ARS"]!!, 1e-9)
        assertEquals(1.0, r.perUsd["USD"]!!, 1e-9)
        assertEquals(4, r.perUsd.size) // ARS, BRL, EUR (once), USD
    }

    @Test
    fun ecbFirstThenUnThroughTheDollar() {
        val ecb = RatesOnline.EcbRates("2026-11-17", mapOf("EUR" to 1.0, "USD" to 1.08, "BRL" to 6.2))
        val table = RatesOnline.combine(ecb, RatesOnline.parseUn(un))
        assertEquals(6.2, table["BRL"]!!, 1e-9) // the ECB's own rate wins
        assertEquals(1543.5 * 1.08, table["ARS"]!!, 1e-6) // ARS per EUR = ARS per USD × USD per EUR
        assertEquals(1543.5 * 1.08 / 6.2, RatesOnline.perMain(table, "BRL", "ARS")!!, 1e-6)
        // Only the UN answered: its own euro rate links the table.
        val unOnly = RatesOnline.combine(null, RatesOnline.parseUn(un))
        assertEquals(5.6 / 0.9, unOnly["BRL"]!!, 1e-9)
        assertNull(RatesOnline.perMain(table, "EUR", "XYZ"))
    }

    /**
     * The Tor path, against a fake local SOCKS5 proxy (no internet): the site's *name* must be sent
     * to the proxy (so Tor resolves it, not the phone), and a chunked HTTP answer must be read whole.
     */
    @Test
    fun torPathSendsTheNameAndReadsChunkedAnswers() {
        val server = ServerSocket(0)
        var askedFor = ""
        var request = ""
        val t = thread {
            server.accept().use { s ->
                val i = s.getInputStream()
                val o = s.getOutputStream()
                i.readNBytes(3); o.write(byteArrayOf(5, 0)) // hello
                val head = i.readNBytes(5) // 5,1,0,3,len
                askedFor = String(i.readNBytes(head[4].toInt()))
                i.readNBytes(2) // port
                o.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                val req = StringBuilder()
                while (!req.endsWith("\r\n\r\n")) req.append(i.read().toChar())
                request = req.toString()
                o.write("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n6\r\n world\r\n0\r\n\r\n".toByteArray())
                o.flush()
            }
        }
        val s = RatesOnline.socksConnect("127.0.0.1", server.localPort, "www.ecb.europa.eu", 443)
        val body = s.use { RatesOnline.httpGet(it, "www.ecb.europa.eu", "/stats/eurofxref/eurofxref-daily.xml") }
        t.join(5_000)
        server.close()
        assertEquals("www.ecb.europa.eu", askedFor)
        assertEquals("hello world", body)
        assertTrue(request.startsWith("GET /stats/eurofxref/eurofxref-daily.xml HTTP/1.1\r\nHost: www.ecb.europa.eu\r\n"))
        assertTrue("generic browser name only", request.contains("User-Agent: Mozilla/5.0\r\n"))
    }
}

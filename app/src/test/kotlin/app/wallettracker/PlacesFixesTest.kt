package app.wallettracker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Geo
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Suggest
import app.wallettracker.domain.TxFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Version 2.2: city search, store suggestions, and "online" as a way of buying (the place stays). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlacesFixesTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 12, 1).toEpochDay()
    private val eur = Account(id = 1, name = "Banca", currency = "EUR", startBalance = 100_000, color = 0)
    private val brl = Account(id = 2, name = "Conta", currency = "BRL", startBalance = 100_000, color = 0)
    private fun data(vararg t: Txn) = AppData(
        accounts = listOf(eur, brl), transactions = t.toList(), mainCurrency = "EUR",
        rates = mapOf("BRL" to Rate("BRL", 6.0, 1)), loaded = true,
    )

    @Test
    fun aBigCityAbroadBeatsVillagesOfTheChosenCountry() {
        Geo.loadCities(ctx)
        // The box says Italy: hundreds of Italian towns start with "Mont", yet Montréal (1.7 million) still shows.
        for (typed in listOf("Mont", "Montr", "Montre", "Montreal")) {
            assertTrue("Montréal after '$typed'", Geo.search(typed, "IT", 8).any { it.name == "Montréal" && it.country == "CA" })
        }
        assertEquals("Montréal", Geo.search("Montreal", "CA").first().name)
        // Towns of the chosen country still come first when they're about as big.
        assertTrue(Geo.search("Mont", "IT", 8).any { it.country == "IT" })
    }

    @Test
    fun storesAreSuggestedFromTheThirdCharacterSpacesIncluded() {
        val d = data(Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 100, accountId = 1, place = "Pão de Açúcar"))
        assertTrue(Suggest.places(d, "Pã", null, null).isEmpty())
        assertEquals(listOf("Pão de Açúcar"), Suggest.places(d, "pao", null, null))
        assertEquals(listOf("Pão de Açúcar"), Suggest.places(d, "Pã ", null, null)) // the space counts as the 3rd
        // A new store: nothing to suggest.
        assertTrue(Suggest.places(d, "Zara", null, null).isEmpty())
    }

    @Test
    fun boughtOnlineKeepsTheCityAndTheCountry() {
        // A phone plan bought online (no city, but a country); a cinema ticket bought on its website.
        val plan = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 5_000, accountId = 2, country = "BR", online = true, place = "Phone company")
        val cinema = Txn(id = 2, kind = TxKind.EXPENSE, date = day, amount = 3_000, accountId = 2, city = "Lyon", country = "FR", online = true, place = "Cinema")
        val shop = Txn(id = 3, kind = TxKind.EXPENSE, date = day, amount = 600, accountId = 1, city = "Lyon", country = "FR")
        val db = WalletDb(ctx, null)
        db.replaceAll(data(plan, cinema, shop))
        val got = db.loadAll()
        assertEquals("BR", got.txnById[1L]!!.country)
        assertEquals("Lyon", got.txnById[2L]!!.city)
        assertTrue(got.txnById[2L]!!.online)

        // On the map the cinema counts in Lyon; the plan (no city) under "online".
        val list = Calc.spendingByCity(got, got.transactions)
        val lyon = list.single { it.key == WalletDb.pinKey("Lyon", "FR") }
        assertEquals(2, lyon.entries)
        assertEquals(mapOf("BRL" to 3_000L, "EUR" to 600L), lyon.byCurrency) // as paid, per currency
        assertEquals(500L + 600L, lyon.amount) // 30 R$ = 5 € (main currency)
        assertEquals(1, list.single { it.key == "online" }.entries)
        val f = TxFilter(cities = setOf(WalletDb.pinKey("Lyon", "FR")))
        assertEquals(listOf(2L, 3L), got.transactions.filter { f.matches(it, { "" }, { "" }) }.map { it.id }.sorted())

        // Giving a store its place (from "stores without a city") keeps the country with "online".
        db.replaceAll(data(plan.copy(country = "", online = false)))
        db.setStoreCity("Phone company", "", "BR", true)
        val again = db.loadAll().txnById[1L]!!
        assertEquals("BR", again.country)
        assertTrue(again.online)
    }
}

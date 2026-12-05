package app.wallettracker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Budget
import app.wallettracker.data.CatPart
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.CityPin
import app.wallettracker.data.Geo
import app.wallettracker.data.LinkKind
import app.wallettracker.data.Rate
import app.wallettracker.data.Trip
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import app.wallettracker.domain.TxFilter
import app.wallettracker.ui.placeCities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Version 2.1: a bill divided into categories, trips, cities (with the bundled world list) and the map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TripsPlacesTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 12, 1).toEpochDay()
    private val eur = Account(id = 1, name = "Banca", currency = "EUR", startBalance = 100_000, color = 0)
    private val brl = Account(id = 2, name = "Conta", currency = "BRL", startBalance = 100_000, color = 0)
    private val cats = listOf(
        Category(5, CategoryKind.EXPENSE, null, "Cibo", "food", 0, 0),
        Category(6, CategoryKind.EXPENSE, null, "Drink", "bar", 0, 1),
        Category(7, CategoryKind.EXPENSE, null, "Serate", "party", 0, 2),
    )
    private fun data(vararg t: Txn, trips: List<Trip> = emptyList(), pins: List<CityPin> = emptyList(), budgets: List<Budget> = emptyList()) = AppData(
        accounts = listOf(eur, brl), categories = cats, transactions = t.toList(), trips = trips, cityPins = pins, budgets = budgets,
        mainCurrency = "EUR", rates = mapOf("BRL" to Rate("BRL", 6.0, 1)), loaded = true,
    )
    private val name: (Long?) -> String = { id -> cats.firstOrNull { it.id == id }?.name ?: "" }

    // ---------------------------------------------------------------- one payment, several categories

    private val club = Txn(
        id = 1, kind = TxKind.EXPENSE, date = day, amount = 10_000, accountId = 1, categoryId = 7, place = "Club",
        parts = listOf(CatPart(7, null, 5_000), CatPart(6, null, 3_000), CatPart(5, null, 2_000)),
    )

    @Test
    fun billDividedIntoCategoriesCountsEachPart() {
        val d = data(club, budgets = listOf(Budget(6, 2_500)))
        assertEquals(listOf(7L to 5_000L, 6L to 3_000L, 5L to 2_000L), Calc.spendingByCategory(d, d.transactions))
        // Still one entry on one account: the balance moves by the total.
        assertEquals(90_000L, Calc.balances(d)[1L])
        // The drinks budget sees only the drinks part (in the current month of the entry).
        val month = app.wallettracker.domain.Period(app.wallettracker.domain.PeriodType.MONTH, LocalDate.ofEpochDay(day))
        assertEquals(3_000L, Calc.budgetUse(d, month).single { it.budget.categoryId == 6L }.spent)
        // Filters and search find it by any of its categories, and by a part's amount.
        assertTrue(TxFilter(categories = setOf(6)).matches(club, name, { "" }))
        assertFalse(TxFilter(categories = setOf(99)).matches(club, name, { "" }))
        assertTrue(TxFilter(query = "drink").matches(club, name, { "" }))
        assertTrue(TxFilter(query = "30").matches(club, name, { "" }))
    }

    // ---------------------------------------------------------------- trips

    @Test
    fun tripTotalsPerDayAndCategory() {
        val trip = Trip(id = 1, name = "Viaggio", startDate = day, endDate = day + 2, city = "Lisboa", country = "PT", currency = "EUR",
            budget = 30_000, limits = mapOf(5L to 10_000L))
        val t1 = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 5_000, accountId = 1, categoryId = 5, tripId = 1)
        val t2 = Txn(id = 2, kind = TxKind.EXPENSE, date = day + 1, amount = 6_000, accountId = 2, categoryId = 6, tripId = 1) // 60 R$ = 10 €
        val t3 = Txn(id = 3, kind = TxKind.EXPENSE, date = day + 1, amount = 1_000, accountId = 1, categoryId = 5)
        val d = data(t1, t2, t3, trips = listOf(trip))
        val use = Calc.tripUse(d, trip, LocalDate.ofEpochDay(day + 1))
        assertEquals(6_000L, use.spent)
        assertEquals(2, use.entries)
        assertEquals(2L, use.daysDone)
        assertEquals(3_000L, use.perDay)
        assertEquals(mapOf(5L to 5_000L, 6L to 1_000L), use.byCategory.toMap())
        assertEquals(3L, trip.days)
        // The trip going on that day (new entries go in it by themselves).
        assertEquals(trip, d.tripOn(day + 1))
        assertNull(d.tripOn(day + 5))
        // Its own list, or the main list without trips.
        assertEquals(listOf(1L, 2L), d.transactions.filter { TxFilter(trips = setOf(1)).matches(it, name, { "" }) }.map { it.id })
        assertEquals(listOf(3L), d.transactions.filter { TxFilter(hideTrips = true).matches(it, name, { "" }) }.map { it.id })
    }

    // ---------------------------------------------------------------- cities

    @Test
    fun spendingByCityJoinsSpellingsAndKeepsOnlineApart() {
        val a = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 1_000, accountId = 1, city = "São Paulo", country = "BR")
        val b = Txn(id = 2, kind = TxKind.EXPENSE, date = day, amount = 2_000, accountId = 1, city = "sao paulo", country = "BR")
        val web = Txn(id = 3, kind = TxKind.EXPENSE, date = day, amount = 500, accountId = 1, online = true)
        val none = Txn(id = 4, kind = TxKind.EXPENSE, date = day, amount = 700, accountId = 1)
        val pay = Txn(id = 5, kind = TxKind.INCOME, date = day, amount = 9_000, accountId = 1, city = "São Paulo", country = "BR")
        val d = data(a, b, web, none, pay)
        val list = Calc.spendingByCity(d, d.transactions)
        assertEquals(2, list.size)
        assertEquals(WalletDb.pinKey("Sao Paulo", "BR"), list[0].key)
        assertEquals(3_000L, list[0].amount)
        assertEquals(2, list[0].entries)
        assertEquals(Calc.CitySpend("online", "", "", 500, 1, mapOf("EUR" to 500L)), list[1])
        val f = TxFilter(cities = setOf(WalletDb.pinKey("SÃO PAULO", "BR")))
        assertEquals(listOf(1L, 2L, 5L), d.transactions.filter { f.matches(it, name, { "" }) }.map { it.id })
    }

    @Test
    fun citiesAndWorldMapAreInsideTheApp() {
        Geo.loadCities(ctx)
        assertTrue(Geo.citiesReady)
        assertEquals("Rio de Janeiro", Geo.search("rio de j", "BR").first().name)
        assertTrue(Geo.search("sao pa", null).any { it.name == "São Paulo" && it.country == "BR" })
        val sp = Geo.locate("sao paulo", "BR")!!
        assertEquals(-23.5, sp.lat, 0.5)
        assertNotNull(Geo.locate("Roma", "IT")) // another name of a big city
        assertNull(Geo.locate("Zzqxw", "IT"))
        assertTrue(Geo.isOnlineWord("Sito"))
        assertEquals("🇧🇷", Geo.flag("BR"))
        val world = Geo.world(ctx)
        assertTrue(world.size > 200)
        assertTrue(world.any { it.country == "BR" } && world.any { it.country == "IT" })
    }

    @Test
    fun mapPlacesCitiesPinsFirstAndListsTheUnknownOnes() {
        Geo.loadCities(ctx)
        val known = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 1_000, accountId = 1, city = "Lisboa", country = "PT")
        val mine = Txn(id = 2, kind = TxKind.EXPENSE, date = day, amount = 1_000, accountId = 1, city = "Vila Inventata", country = "PT")
        val other = Txn(id = 3, kind = TxKind.EXPENSE, date = day, amount = 1_000, accountId = 1, city = "Borgo Sconosciuto", country = "IT")
        val web = Txn(id = 4, kind = TxKind.EXPENSE, date = day, amount = 1_000, accountId = 1, online = true)
        val d = data(known, mine, other, web, pins = listOf(CityPin("Vila Inventata", "PT", 40.0, -8.0)))
        val placed = placeCities(d, Calc.spendingByCity(d, d.transactions))
        assertEquals(setOf("Lisboa", "Vila Inventata"), placed.spots.map { it.spend.city }.toSet())
        assertEquals(40.0, placed.spots.single { it.spend.city == "Vila Inventata" }.lat, 0.0)
        assertEquals(listOf("Borgo Sconosciuto"), placed.unplaced.map { it.city })
        assertEquals("online", placed.online?.key)
    }

    // ---------------------------------------------------------------- saving

    @Test
    fun backupKeepsTripsPinsPartsAndPlaces() {
        val trip = Trip(id = 3, name = "Mare", startDate = day, endDate = day + 6, city = "Faro", country = "PT", currency = "EUR",
            budget = 50_000, limits = mapOf(5L to 20_000L, 6L to 5_000L), note = "nota", createdAt = 7)
        val t = club.copy(city = "Faro", country = "PT", tripId = 3)
        val web = Txn(id = 2, kind = TxKind.EXPENSE, date = day, amount = 999, accountId = 1, place = "Negozio web", online = true)
        val pin = CityPin("Vila Inventata", "PT", 40.25, -8.5)
        val back = Backup.import(Backup.export(data(t, web, trips = listOf(trip), pins = listOf(pin))))
        assertEquals(listOf(trip), back.trips)
        assertEquals(listOf(pin), back.cityPins)
        assertEquals(listOf(t, web), back.transactions.sortedBy { it.id })
    }

    @Test
    fun databaseKeepsEverythingNew() {
        val trip = Trip(id = 1, name = "Mare", startDate = day, endDate = day + 2, currency = "EUR", limits = mapOf(5L to 1_000L), createdAt = 5)
        val purchase = Txn(id = 10, kind = TxKind.EXPENSE, date = day, amount = 10_000, accountId = 1, categoryId = 5, place = "Bar Centrale", createdAt = 1)
        val fee = Txn(id = 11, kind = TxKind.EXPENSE, date = day, amount = 100, accountId = 1, linkedTo = 10, link = LinkKind.FEE, createdAt = 2)
        val placedAlready = Txn(id = 12, kind = TxKind.EXPENSE, date = day, amount = 500, accountId = 1, place = "bar centrale", city = "Porto", country = "PT", createdAt = 3)
        val pin = CityPin("Vila Inventata", "PT", 40.0, -8.0)
        val db = WalletDb(ctx, null)
        db.replaceAll(data(club.copy(createdAt = 4), purchase, fee, placedAlready, trips = listOf(trip), pins = listOf(pin)))
        var got = db.loadAll()
        assertEquals(listOf(trip), got.trips)
        assertEquals(listOf(pin), got.cityPins)
        assertEquals(club.parts, got.txnById[1L]!!.parts)

        // Putting a purchase in a trip takes its fee along; deleting the trip keeps the entries.
        db.setTrip(listOf(10L), 1L)
        got = db.loadAll()
        assertEquals(1L, got.txnById[10L]!!.tripId)
        assertEquals(1L, got.txnById[11L]!!.tripId)
        db.deleteTrip(1L)
        got = db.loadAll()
        assertTrue(got.trips.isEmpty())
        assertEquals(4, got.transactions.size)
        assertTrue(got.transactions.all { it.tripId == null })

        // A store gets its city: only its entries that have none (any upper/lower case).
        assertEquals(1, db.setStoreCity("BAR CENTRALE", "Lisboa", "PT", false))
        got = db.loadAll()
        assertEquals("Lisboa", got.txnById[10L]!!.city)
        assertEquals("Porto", got.txnById[12L]!!.city)

        // The bill back to one category: its parts go.
        db.upsertTxn(got.txnById[1L]!!.copy(parts = emptyList()))
        assertTrue(db.loadAll().txnById[1L]!!.parts.isEmpty())
        db.close()
    }
}

package app.wallettracker

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Category
import app.wallettracker.data.Defaults
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The phone's database is version 2. This builds a version-2 database (from the user's real
 * backup when one is in app/build/real-backup/backup.json, otherwise from sample data), opens it
 * with the new app code exactly as the phone will, and checks nothing is lost and the
 * sub-categories are added.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val real = File("build/real-backup/backup.json")

    @Test
    fun upgradeFromVersion2KeepsEverything() {
        val before = if (real.exists()) Backup.import(real.readText()) else sample()
        val name = "migration-test.db"
        ctx.deleteDatabase(name)

        // 1. A database exactly as version 2 of the app made it.
        val schema = WalletDb(ctx, null)
        object : SQLiteOpenHelper(ctx, name, null, 2) {
            override fun onCreate(db: SQLiteDatabase) {
                schema.createV1(db)
                schema.upgradeToV2(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }.apply { writeV2(writableDatabase, before); close() }

        // 2. Open it with the new code: this runs the upgrade to version 3.
        val db = WalletDb(ctx, name)
        val after = db.loadAll()
        db.close()

        // 3. Nothing lost or changed (except the unused "Mance" category being hidden).
        assertEquals(before.mainCurrency, after.mainCurrency)
        // The upgrade gives every account today's balance date; everything else must be identical.
        assertEquals(before.accounts.sortedBy { it.id }, after.accounts.sortedBy { it.id }.map { it.copy(balanceDate = 0) })
        assertTrue(after.accounts.all { it.balanceDate == java.time.LocalDate.now().toEpochDay() })
        val tipsId = before.categories.find { it.key == "tips" }?.id
        assertEquals(
            before.categories.sortedBy { it.id }.map { if (it.id == tipsId && before.transactions.none { t -> t.categoryId == it.id }) it.copy(archived = true) else it },
            after.categories.sortedBy { it.id },
        )
        assertEquals(before.transactions.sortedBy { it.id }, after.transactions.sortedBy { it.id })
        assertEquals(before.rates, after.rates)
        assertEquals(before.recurring.sortedBy { it.id }, after.recurring.sortedBy { it.id })
        assertEquals(before.budgets.toSet(), after.budgets.toSet())
        assertEquals(Calc.balances(before), Calc.balances(after))

        // 4. The user's sub-categories were added to the matching categories.
        val keyOf = after.categories.associate { it.id to it.key }
        val expected = Defaults.subcategories.filterKeys { k -> after.categories.any { it.key == k } }
        expected.forEach { (key, list) ->
            val got = after.subcategories.filter { keyOf[it.categoryId] == key }.sortedBy { it.sort }.map { Triple(it.name, it.emoji, it.icon) }
            assertEquals("sub-categories of $key", list.map { Triple(it.name, it.emoji, it.icon) }, got)
        }
        assertTrue(after.subcategories.isNotEmpty())
        // 5. Version 7: the (empty) savings goals table exists and loads.
        assertTrue(after.goals.isEmpty())
        // 6. Version 8: every sub-category has its name in both languages (built-in ones the hand-written ones).
        assertTrue(after.subcategories.all { it.names.keys.containsAll(listOf("it", "en")) })
        val keyOfCat = after.categories.associate { it.id to it.key }
        assertEquals("Train", after.subcategories.first { it.name == "Treno" && keyOfCat[it.categoryId] == "transport" }.names["en"])
        assertTrue(after.platforms.isEmpty())
        // 7. Version 9: trips and city pins exist (empty); entries have no city, trip or parts yet.
        assertTrue(after.trips.isEmpty() && after.cityPins.isEmpty())
        assertTrue(after.transactions.all { it.city == "" && it.country == "" && !it.online && it.tripId == null && it.parts.isEmpty() })

        println("RESULT source=${if (real.exists()) "real backup" else "sample"} accounts=${after.accounts.size} categories=${after.categories.size} " +
            "entries=${after.transactions.size} subcategories=${after.subcategories.size} tipsArchived=${after.categories.find { it.key == "tips" }?.archived}")
    }

    /** The phone is on version 3 (sub-categories without emoji): upgrading keeps them and adds the emojis. */
    @Test
    fun upgradeFromVersion3AddsEmojis() {
        val before = if (real.exists()) Backup.import(real.readText()) else sample()
        val name = "migration-test-v3.db"
        ctx.deleteDatabase(name)
        val schema = WalletDb(ctx, null)
        object : SQLiteOpenHelper(ctx, name, null, 3) {
            override fun onCreate(db: SQLiteDatabase) {
                schema.createV1(db)
                schema.upgradeToV2(db)
                schema.upgradeToV3(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }.apply {
            val db = writableDatabase
            writeV2(db, before)
            // Version-3 sub-categories: name only, plus one the user made (no emoji to add).
            val transport = before.categories.first { it.key == "transport" }.id
            listOf("Uber", "Treno", "Mio taxi").forEachIndexed { i, n ->
                db.insertOrThrow("subcategories", null, ContentValues().apply { put("category_id", transport); put("name", n); put("sort", i) })
            }
            close()
        }
        val db = WalletDb(ctx, name)
        val after = db.loadAll()
        db.close()
        assertEquals(before.transactions.sortedBy { it.id }, after.transactions.sortedBy { it.id })
        assertEquals(
            listOf(Triple("Uber", "🚕", "taxi"), Triple("Treno", "🚆", "train"), Triple("Mio taxi", "", "")),
            after.subcategories.sortedBy { it.sort }.map { Triple(it.name, it.emoji, it.icon) },
        )
    }

    private fun sample(): AppData {
        val cats = Defaults.categories.mapIndexed { i, c -> Category(i + 1L, c.kind, c.key, "", c.icon, c.color.toInt(), i) } +
            Category(99, app.wallettracker.data.CategoryKind.INCOME, "tips", "", "savings", 0, 99)
        return AppData(
            accounts = listOf(Account(1, "Conto", "EUR", 10_000, 0), Account(2, "BR", "BRL", 5_000, 0)),
            categories = cats,
            transactions = listOf(Txn(1, TxKind.EXPENSE, 20_000, 1_234, categoryId = 6, accountId = 1, note = "Uber", createdAt = 1)),
            mainCurrency = "EUR", rates = mapOf("BRL" to Rate("BRL", 6.2, 1)), loaded = true,
        )
    }

    /** Writes data using only version-2 columns (what the phone has today). */
    private fun writeV2(db: SQLiteDatabase, d: AppData) {
        d.accounts.forEach { a ->
            db.insertOrThrow("accounts", null, ContentValues().apply {
                put("id", a.id); put("name", a.name); put("currency", a.currency); put("start_balance", a.startBalance)
                put("color", a.color); put("sort", a.sort); put("archived", if (a.archived) 1 else 0); put("type", a.type.name)
            })
        }
        d.categories.forEach { c ->
            db.insertOrThrow("categories", null, ContentValues().apply {
                put("id", c.id); put("kind", c.kind.name); put("key", c.key); put("name", c.name); put("icon", c.icon)
                put("color", c.color); put("sort", c.sort); put("archived", if (c.archived) 1 else 0)
            })
        }
        d.transactions.forEach { t ->
            db.insertOrThrow("transactions", null, ContentValues().apply {
                put("id", t.id); put("kind", t.kind.name); put("date", t.date); put("amount", t.amount)
                put("category_id", t.categoryId); put("account_id", t.accountId); put("to_account_id", t.toAccountId)
                put("amount_in", t.amountIn); put("fee", t.fee); put("note", t.note); put("created_at", t.createdAt); put("recurring_id", t.recurringId)
            })
            t.splits.forEach { s ->
                db.insertOrThrow("split_parts", null, ContentValues().apply { put("tx_id", t.id); put("account_id", s.accountId); put("amount", s.amount) })
            }
        }
        d.recurring.forEach { r ->
            db.insertOrThrow("recurring", null, ContentValues().apply {
                put("id", r.id); put("kind", r.kind.name); put("amount", r.amount); put("category_id", r.categoryId)
                put("account_id", r.accountId); put("to_account_id", r.toAccountId); put("fee", r.fee); put("note", r.note)
                put("frequency", r.frequency.name); put("start_date", r.startDate); put("next_date", r.nextDate); put("active", if (r.active) 1 else 0)
            })
        }
        d.budgets.forEach { b -> db.insertOrThrow("budgets", null, ContentValues().apply { put("category_id", b.categoryId); put("amount", b.amount) }) }
        d.rates.values.forEach { r ->
            db.insertOrThrow("rates", null, ContentValues().apply { put("currency", r.currency); put("per_main", r.perMain); put("updated_at", r.updatedAt) })
        }
        db.insertOrThrow("meta", null, ContentValues().apply { put("key", "main_currency"); put("value", d.mainCurrency) })
    }
}

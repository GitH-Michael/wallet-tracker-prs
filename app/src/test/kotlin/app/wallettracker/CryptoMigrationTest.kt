package app.wallettracker

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.createV1
import app.wallettracker.data.upgradeToV2
import app.wallettracker.data.upgradeToV3
import app.wallettracker.data.upgradeToV4
import app.wallettracker.data.upgradeToV5
import app.wallettracker.data.upgradeToV6
import app.wallettracker.data.upgradeToV7
import app.wallettracker.data.upgradeToV8
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Chain
import app.wallettracker.data.Holding
import app.wallettracker.data.PriceProvider
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.data.loadAll
import app.wallettracker.data.replaceHoldings
import app.wallettracker.data.upgradeToV9
import app.wallettracker.domain.Calc
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ticket #14: the version 8 to 9 upgrade (crypto wallets) keeps everything; backups carry wallets and read old files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoMigrationTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun upgradeFromVersion8KeepsEverything() {
        val name = "migration-v8.db"
        ctx.deleteDatabase(name)
        val schema = WalletDb(ctx, null)
        object : SQLiteOpenHelper(ctx, name, null, 8) {
            override fun onCreate(db: SQLiteDatabase) {
                schema.createV1(db); schema.upgradeToV2(db); schema.upgradeToV3(db); schema.upgradeToV4(db)
                schema.upgradeToV5(db); schema.upgradeToV6(db); schema.upgradeToV7(db); schema.upgradeToV8(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }.apply {
            val db = writableDatabase
            val cat = db.insertOrThrow("categories", null, ContentValues().apply { put("kind", "EXPENSE"); put("name", "Spesa"); put("icon", "cart"); put("color", 0) })
            listOf(Triple(1L, "Conto", "EUR"), Triple(2L, "Nubank", "BRL")).forEach { (id, n, cur) ->
                db.insertOrThrow("accounts", null, ContentValues().apply {
                    put("id", id); put("name", n); put("currency", cur); put("start_balance", 150_000L * id)
                    put("color", 0); put("sort", id); put("archived", 0); put("type", "BANK")
                })
            }
            (1..40).forEach { i ->
                db.insertOrThrow("transactions", null, ContentValues().apply {
                    put("kind", "EXPENSE"); put("date", 1_760_000_000_000L + i * 86_400_000L); put("amount", 1_000L + i)
                    put("category_id", cat); put("account_id", 1 + i % 2); put("note", "Spesa $i"); put("created_at", i)
                })
            }
            close()
        }

        val db = WalletDb(ctx, name)
        val after = db.loadAll()
        assertEquals(listOf("Conto", "Nubank"), after.accounts.map { it.name })
        assertTrue(after.accounts.all { it.chain == null && it.watchKey == "" && !it.isWallet })
        assertEquals(40, after.transactions.size)
        assertEquals(150_000L - (1..40).filter { it % 2 == 0 }.sumOf { 1_000L + it }, Calc.balances(after)[1])
        assertTrue(after.holdings.isEmpty())

        // The new table works on the upgraded database, and goes when its wallet goes.
        val w = db.upsertAccount(Account(name = "Cold", color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.BITCOIN, watchKey = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"))
        db.replaceHoldings(w, listOf(Holding(w, "BTC", "Bitcoin", null, "0.5", "56152.8", 7)))
        val withWallet = db.loadAll()
        assertEquals(Chain.BITCOIN, withWallet.accountById[w]!!.chain)
        assertEquals(2_807_640L, withWallet.walletValue(w))
        db.close()
    }

    /** Ticket #30: the version 9 to 10 upgrade gives holdings a price source (unknown for old rows) and keeps them. */
    @Test
    fun upgradeFromVersion9KeepsHoldings() {
        val name = "migration-v9.db"
        ctx.deleteDatabase(name)
        val schema = WalletDb(ctx, null)
        object : SQLiteOpenHelper(ctx, name, null, 9) {
            override fun onCreate(db: SQLiteDatabase) {
                schema.createV1(db); schema.upgradeToV2(db); schema.upgradeToV3(db); schema.upgradeToV4(db)
                schema.upgradeToV5(db); schema.upgradeToV6(db); schema.upgradeToV7(db); schema.upgradeToV8(db)
                upgradeToV9(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }.apply {
            val db = writableDatabase
            db.insertOrThrow("accounts", null, ContentValues().apply {
                put("id", 1L); put("name", "Conto"); put("currency", "EUR"); put("start_balance", 150_000L)
                put("color", 0); put("sort", 1); put("archived", 0); put("type", "BANK")
            })
            db.insertOrThrow("accounts", null, ContentValues().apply {
                put("id", 2L); put("name", "Cold"); put("currency", "EUR"); put("start_balance", 0L); put("color", 0); put("sort", 2)
                put("archived", 0); put("type", "CRYPTO_WALLET"); put("chain", "ETHEREUM"); put("watch_key", "0xabc")
            })
            listOf(Triple("ETH", null, "2000"), Triple("USDC", "0xA0b8", "0.92"), Triple("SPAM", "0xdead", null)).forEach { (s, c, p) ->
                db.insertOrThrow("holdings", null, ContentValues().apply {
                    put("account_id", 2L); put("symbol", s); put("name", s); put("contract", c); put("amount", "1.5")
                    put("price_eur", p); put("refreshed_at", 7L)
                })
            }
            close()
        }

        val db = WalletDb(ctx, name)
        val after = db.loadAll()
        assertEquals(listOf("Conto", "Cold"), after.accounts.map { it.name })
        assertEquals(listOf("ETH", "USDC", "SPAM"), after.holdings.map { it.symbol })
        assertEquals(listOf("2000", "0.92", null), after.holdings.map { it.priceEur })
        assertTrue(after.holdings.all { it.priceSource == null && it.refreshedAt == 7L })
        assertEquals(300_138L, after.walletValue(2))

        db.replaceHoldings(2, listOf(Holding(2, "ETH", "Ether", null, "1", "2000", 9, PriceProvider.COINGECKO)))
        assertEquals(PriceProvider.COINGECKO, db.loadAll().holdings.single().priceSource)
        db.close()
    }

    private fun withWallet() = AppData(
        accounts = listOf(
            Account(id = 1, name = "Conto", currency = "EUR", startBalance = 10_000, color = 0),
            Account(id = 2, name = "Cold", currency = "EUR", startBalance = 0, color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.BITCOIN, watchKey = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"),
        ),
        holdings = listOf(Holding(2, "BTC", "Bitcoin", null, "0.5", "56152.8", 7, PriceProvider.COINGECKO)),
        transactions = listOf(Txn(id = 1, kind = TxKind.EXPENSE, date = 20_000, amount = 1_234, categoryId = null, accountId = 1, note = "Uber", createdAt = 1)),
        mainCurrency = "EUR", rates = mapOf("BRL" to Rate("BRL", 6.2, 1)),
    )

    @Test
    fun backupRoundTripKeepsWallets() {
        val back = Backup.import(Backup.export(withWallet()))
        assertEquals(withWallet().accounts, back.accounts)
        assertEquals(withWallet().holdings, back.holdings)
        assertEquals(2_807_640L, Calc.balances(back)[2])
    }

    @Test
    fun oldVersion7BackupStillReads() {
        val json = JSONObject(Backup.export(withWallet().copy(accounts = withWallet().accounts.take(1), holdings = emptyList())))
        json.put("version", 7)
        json.remove("holdings")
        val back = Backup.import(json.toString())
        assertEquals(listOf("Conto"), back.accounts.map { it.name })
        assertNull(back.accounts.single().chain)
        assertTrue(back.holdings.isEmpty())
        assertEquals(1, back.transactions.size)
    }
}

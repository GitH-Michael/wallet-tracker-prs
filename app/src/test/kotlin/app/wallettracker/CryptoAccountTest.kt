package app.wallettracker

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.CryptoPrices
import app.wallettracker.data.Holding
import app.wallettracker.data.PriceQuote
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoAccountTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val bank = Account(id = 1, name = "Conto", startBalance = 100_000, color = 0)
    private val wallet = Account(id = 2, name = "Coins", type = AccountType.CRYPTO, color = 0)
    private val buy = Txn(id = 1, kind = TxKind.TRANSFER, date = 20_400, amount = 50_000, accountId = 1, toAccountId = 2)
    private val btc = Holding(2, "BTC", "0.015", "60000", 1_700_000_000_000, CryptoPrices.KRAKEN)
    private val xmr = Holding(2, "XMR", "3", "150.5")
    private val savedFetch = CryptoPrices.fetch

    @After
    fun restoreFetch() {
        CryptoPrices.fetch = savedFetch
    }

    @Test
    fun upgradeFromVersion9KeepsEverythingAndAddsNoHoldings() {
        val name = "crypto-migration-test.db"
        ctx.deleteDatabase(name)
        val schema = WalletDb(ctx, null)
        object : SQLiteOpenHelper(ctx, name, null, 9) {
            override fun onCreate(db: SQLiteDatabase) {
                schema.createV1(db)
                schema.upgradeToV2(db)
                schema.upgradeToV3(db)
                schema.upgradeToV4(db)
                schema.upgradeToV5(db)
                schema.upgradeToV6(db)
                schema.upgradeToV7(db)
                schema.upgradeToV8(db)
                schema.upgradeToV9(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }.apply {
            val bankId = schema.upsertAccountIn(writableDatabase, bank.copy(id = 0))
            assertEquals(bank.id, bankId)
            schema.upsertTxnIn(writableDatabase, buy.copy(id = 0, toAccountId = null, kind = TxKind.EXPENSE))
            close()
        }

        val db = WalletDb(ctx, name)
        val after = db.loadAll()
        assertEquals(listOf(bank.name), after.accounts.map { it.name })
        assertEquals(1, after.transactions.size)
        assertEquals(emptyList<Holding>(), after.holdings)
        assertEquals(50_000L, Calc.balances(after)[bank.id])

        val walletId = db.saveCryptoAccount(wallet.copy(id = 0), listOf(btc, xmr))
        assertEquals(listOf("BTC", "XMR"), db.loadAll().holdingsOf[walletId]?.map { it.symbol })
        db.deleteAccount(walletId)
        assertEquals(emptyList<Holding>(), db.loadAll().holdings)
        db.close()
    }

    @Test
    fun backupKeepsHoldingsAndAnOlderBackupStillRestores() {
        val data = AppData(mainCurrency = "EUR", accounts = listOf(bank, wallet), transactions = listOf(buy), holdings = listOf(btc, xmr))
        val restored = Backup.import(Backup.export(data))
        assertEquals(listOf(btc, xmr), restored.holdings)
        assertEquals(Calc.balances(data), Calc.balances(restored))

        val old = JSONObject(Backup.export(data.copy(accounts = listOf(bank), transactions = emptyList(), holdings = emptyList())))
        old.remove("holdings")
        old.put("version", 8)
        val fromOld = Backup.import(old.toString())
        assertEquals(listOf(bank.name), fromOld.accounts.map { it.name })
        assertEquals(emptyList<Holding>(), fromOld.holdings)
    }

    @Test
    fun cryptoBalanceIsTheValueOfItsCoinsNotItsTransfers() {
        val data = AppData(mainCurrency = "EUR", accounts = listOf(bank, wallet), transactions = listOf(buy), holdings = listOf(btc, xmr))
        val balances = Calc.balances(data)
        assertEquals(50_000L, balances[bank.id])
        assertEquals(90_000L + 45_150L, balances[wallet.id])
        assertEquals("EUR", data.currencyOf(buy.copy(accountId = 2, toAccountId = 1)))
    }

    @Test
    fun krakenPricesAreReadForEveryCoinIncludingDai() {
        val json = javaClass.getResource("/crypto/price-kraken-ticker.json")!!.readText()
        val prices = CryptoPrices.parseKraken(json)
        assertEquals(CryptoPrices.coins.toSet(), prices.keys)
        assertTrue(prices.values.all { it.toBigDecimal().signum() > 0 })
    }

    @Test
    fun krakenErrorFallsBackToCoinGeckoAndTypedPricesStay() {
        CryptoPrices.fetch = { url ->
            if ("kraken" in url) """{"error":["EGeneral:Unavailable"]}""" else """{"bitcoin":{"eur":61000.5},"monero":{"eur":160}}"""
        }
        val quote = CryptoPrices.quote()
        assertEquals(PriceQuote(mapOf("BTC" to "61000.5", "XMR" to "160"), CryptoPrices.COINGECKO), quote)
        val priced = CryptoPrices.apply(listOf(btc, xmr), quote, 5)
        assertEquals(btc.copy(priceEur = "61000.5", pricedAt = 5, priceSource = CryptoPrices.COINGECKO), priced[0])
        assertEquals(xmr, priced[1])
    }
}

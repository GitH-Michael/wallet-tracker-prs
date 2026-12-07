package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A damaged rate in a backup is skipped instead of failing the whole restore. (Contributed by GitH-Michael, PR 6.) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RestoreRateGuardTest {
    @Test
    fun restoringABackupKeepsNoRateOfZeroOrLessOrNotANumber() {
        val app: WalletApp = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        val original = AppData(
            mainCurrency = "EUR",
            accounts = listOf(
                Account(id = 1, name = "Conto", startBalance = 120_000, color = 0),
                Account(id = 2, name = "Dollars", currency = "USD", startBalance = 5_000, color = 0),
            ),
            categories = listOf(Category(id = 10, kind = CategoryKind.EXPENSE, key = "food", icon = "restaurant", color = 0)),
            transactions = listOf(Txn(id = 1, kind = TxKind.EXPENSE, date = 20_400, amount = 1_250, categoryId = 10, accountId = 1)),
            rates = mapOf(
                "USD" to Rate("USD", 1.1, 5),
                "GBP" to Rate("GBP", 0.85, 5),
                "CHF" to Rate("CHF", 0.9, 5),
                "JPY" to Rate("JPY", 160.0, 5),
            ),
        )
        val root = JSONObject(Backup.export(original))
        val rates = root.getJSONArray("rates")
        (0 until rates.length()).map { rates.getJSONObject(it) }.forEach { o ->
            when (o.getString("currency")) {
                "GBP" -> o.put("perMain", 0)
                "CHF" -> o.put("perMain", -2.5)
                "JPY" -> o.put("perMain", "lots")
            }
        }

        val restored = Backup.import(root.toString())
        runBlocking { app.repo.replaceAll(restored) }
        val d = app.repo.data.value

        assertEquals(setOf("USD"), d.rates.keys)
        assertEquals(1.1, d.rates.getValue("USD").perMain, 0.0)
        listOf("GBP", "CHF", "JPY").forEach { assertFalse(it, d.fx.hasRate(it)) }
        assertNull(d.fx.perMain("JPY"))
        assertEquals(original.accounts.map { it.name to it.startBalance }, d.accounts.map { it.name to it.startBalance })
        assertEquals(original.transactions.map { it.amount to it.categoryId }, d.transactions.map { it.amount to it.categoryId })
        assertEquals("EUR", d.mainCurrency)
    }
}

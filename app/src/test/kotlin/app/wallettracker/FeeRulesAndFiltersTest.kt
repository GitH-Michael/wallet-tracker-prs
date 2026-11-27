package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.LinkKind
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import app.wallettracker.domain.FEES_ID
import app.wallettracker.domain.LinkFilter
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.domain.TxFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 1.9.0: fees locked to their purchase, fee/refund saved with the payment, and the new filters. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeeRulesAndFiltersTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun feeSavedWithThePaymentTakesItsAccountDayAndPlatform() {
        val db = WalletDb(ctx, null)
        val card = db.upsertAccount(Account(name = "Carta", color = 0))
        val buy = Txn(kind = TxKind.EXPENSE, date = 20_000, amount = 36_000, accountId = card, viaId = 7, note = "Casa vacanze")
        val id = db.insertWithLinked(buy, WalletDb.feeFor(buy, 360))
        val fee = db.loadAll().transactions.single { it.link == LinkKind.FEE }
        assertEquals(id, fee.linkedTo)
        assertEquals(card, fee.accountId)
        assertEquals(20_000L, fee.date)
        assertEquals(7L, fee.viaId)
        assertNull(fee.categoryId)
        db.close()
    }

    @Test
    fun refundSavedWithThePaymentIsLinkedIncome() {
        val db = WalletDb(ctx, null)
        val bank = db.upsertAccount(Account(name = "Banca", color = 0))
        val buy = Txn(kind = TxKind.EXPENSE, date = 20_000, amount = 10_000, accountId = bank)
        val id = db.insertWithLinked(buy, Txn(kind = TxKind.INCOME, date = 20_003, amount = 2_500, accountId = bank, link = LinkKind.REFUND, note = "Bruno"))
        val refund = db.loadAll().transactions.single { it.kind == TxKind.INCOME }
        assertEquals(id, refund.linkedTo)
        assertEquals(LinkKind.REFUND, refund.link)
        assertEquals(20_003L, refund.date)
        db.close()
    }

    @Test
    fun editingThePaymentMovesItsFeeToo() {
        val db = WalletDb(ctx, null)
        val a = db.upsertAccount(Account(name = "A", color = 0))
        val b = db.upsertAccount(Account(name = "B", color = 0))
        val buy = Txn(kind = TxKind.EXPENSE, date = 20_000, amount = 1_000, accountId = a)
        val id = db.insertWithFee(buy, 10)
        db.upsertTxn(buy.copy(id = id, date = 20_005, accountId = b, viaId = 3))
        val fee = db.loadAll().transactions.single { it.link == LinkKind.FEE }
        assertEquals(20_005L, fee.date)
        assertEquals(b, fee.accountId)
        assertEquals(3L, fee.viaId)
        db.close()
    }

    @Test
    fun deletingThePaymentDeletesItsFeeAndUnlinksItsRefund() {
        val db = WalletDb(ctx, null)
        val a = db.upsertAccount(Account(name = "A", color = 0))
        val buy = Txn(kind = TxKind.EXPENSE, date = 20_000, amount = 1_000, accountId = a)
        val id = db.insertWithFee(buy, 10)
        db.upsertTxn(Txn(kind = TxKind.INCOME, date = 20_001, amount = 500, accountId = a, linkedTo = id, link = LinkKind.REFUND))
        db.deleteTxn(id)
        val left = db.loadAll().transactions
        assertEquals(1, left.size)
        assertEquals(TxKind.INCOME, left.single().kind)
        assertNull(left.single().linkedTo)
        db.close()
    }

    @Test
    fun aFeeAlwaysCountsUnderCommissioniEvenWithACategoryStored() {
        val today = LocalDate.now().toEpochDay()
        val food = Category(id = 5, kind = CategoryKind.EXPENSE, name = "Cibo", icon = "food", color = 0)
        val buy = Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 1_000, categoryId = 5, accountId = 1)
        val fee = Txn(id = 2, kind = TxKind.EXPENSE, date = today, amount = 10, categoryId = 5, accountId = 1, linkedTo = 1, link = LinkKind.FEE)
        val d = AppData(accounts = listOf(Account(id = 1, name = "A", color = 0)), categories = listOf(food), transactions = listOf(fee, buy), loaded = true)
        val by = Calc.spendingByCategory(d, Period(PeriodType.MONTH)).toMap()
        assertEquals(1_000L, by[5])
        assertEquals(10L, by[FEES_ID])
    }

    @Test
    fun newFilters() {
        val buy = Txn(id = 1, kind = TxKind.EXPENSE, date = 1, amount = 1_000, categoryId = 5, subcategoryId = 50, accountId = 1, place = "Lidl Centro", viaId = 9)
        val fee = Txn(id = 2, kind = TxKind.EXPENSE, date = 1, amount = 10, accountId = 1, linkedTo = 1, link = LinkKind.FEE)
        val transfer = Txn(id = 3, kind = TxKind.TRANSFER, date = 1, amount = 5_000, accountId = 1, toAccountId = 2, fee = 200)
        val refund = Txn(id = 4, kind = TxKind.INCOME, date = 2, amount = 300, categoryId = 8, accountId = 1, linkedTo = 1, link = LinkKind.REFUND, debtId = 77)
        val other = Txn(id = 5, kind = TxKind.EXPENSE, date = 1, amount = 700, categoryId = 5, subcategoryId = 51, accountId = 1)
        val all = listOf(buy, fee, transfer, refund, other)
        fun ids(f: TxFilter) = all.filter {
            f.matches(it, { "" }, { "" }, hasLinked = { id -> id == 1L }, peopleOf = { t -> if (t.debtId == 77L) setOf(3L) else emptySet() })
        }.map { it.id }

        assertEquals(listOf(2L, 3L), ids(TxFilter(categories = setOf(FEES_ID))))          // "Commissioni": linked fees and transfer fees
        assertEquals(listOf(1L), ids(TxFilter(subcategories = setOf(50))))                // one sub-category only
        assertEquals(listOf(1L, 5L), ids(TxFilter(categories = setOf(5))))                // the whole category (not its fee)
        assertEquals(listOf(1L, 2L, 3L), ids(TxFilter(categories = setOf(FEES_ID), subcategories = setOf(50))))
        assertEquals(listOf(1L), ids(TxFilter(places = setOf("lidl centro"))))           // upper/lower case doesn't matter
        assertEquals(listOf(1L), ids(TxFilter(platforms = setOf(9))))
        assertEquals(listOf(4L), ids(TxFilter(links = setOf(LinkFilter.REFUNDS))))
        assertEquals(listOf(1L), ids(TxFilter(links = setOf(LinkFilter.WITH_LINKED))))
        assertEquals(listOf(4L), ids(TxFilter(links = setOf(LinkFilter.DEBTS))))
        assertEquals(listOf(4L), ids(TxFilter(people = setOf(3))))
        assertEquals(2, TxFilter(categories = setOf(5), subcategories = setOf(50), places = setOf("x")).count) // category+sub = one filter
        assertTrue(TxFilter.isFee(fee) && TxFilter.isFee(transfer))
        assertFalse(TxFilter.isFee(buy))
    }
}

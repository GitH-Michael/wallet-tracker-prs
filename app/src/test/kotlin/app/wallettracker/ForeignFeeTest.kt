package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.LinkKind
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The automatic fee on payments in a foreign currency (set per account). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ForeignFeeTest {

    @Test
    fun feeMaths() {
        assertEquals(8L, Calc.foreignFee(799, 1.0))        // 7,99 € at 1% = 0,08 €
        assertEquals(360L, Calc.foreignFee(36_000, 1.0))   // 360 R$ at 1% = 3,60 R$
        assertEquals(120L, Calc.foreignFee(7_990, 1.5))    // 79,90 € at 1,5% = 1,20 €
        assertEquals(0L, Calc.foreignFee(7_990, 0.0))      // no fee set: nothing
    }

    @Test
    fun purchaseAndFeeAreSavedTogetherAndLinked() {
        val db = WalletDb(ApplicationProvider.getApplicationContext(), null) // in memory
        val card = db.upsertAccount(Account(name = "Carta", color = 0, foreignFeePct = 1.0))
        val id = db.insertWithFee(Txn(kind = TxKind.EXPENSE, date = 20_000, amount = 799, accountId = card, note = "Pub"), 8)
        val d = db.loadAll()
        assertEquals(1.0, d.accounts.single().foreignFeePct, 0.0)
        val fee = d.transactions.single { it.link == LinkKind.FEE }
        assertEquals(id, fee.linkedTo)
        assertEquals(8L, fee.amount)
        assertEquals(card, fee.accountId)
        assertEquals(20_000L, fee.date)
        assertEquals(listOf(fee), d.linkedTo[id])
        db.close()
    }

    @Test
    fun backupKeepsTheAccountsFee() {
        val acc = Account(id = 1, name = "Carta", color = 0, foreignFeePct = 1.5)
        assertEquals(1.5, Backup.import(Backup.export(AppData(accounts = listOf(acc), loaded = true))).accounts.single().foreignFeePct, 0.0)
    }
}

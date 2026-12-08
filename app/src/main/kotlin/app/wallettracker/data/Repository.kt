package app.wallettracker.data

import android.content.Context
import app.wallettracker.R
import app.wallettracker.domain.Recurrence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Everything the first-launch setup decided, saved in one go. Negative ids are new items. */
data class SetupPlan(
    val mainCurrency: String,
    val rates: Map<String, Double>,
    val accounts: List<Account>,
    val archivedCategoryIds: Set<Long>,
    val newCategories: List<Category>,
    val recurring: List<Recurring>,
    val budgets: List<Budget>,
    val platforms: List<String> = emptyList(),
)

/** A rate can be stored and divided by only when it is above 0 and finite. */
internal fun usableRate(v: Double) = v > 0.0 && v.isFinite()

/** Whether changing the main currency to [newMain] re-expresses the rates (true) or clears them all (false). */
fun AppData.keepsRatesOnMainChange(newMain: String): Boolean = rates[newMain]?.perMain?.let(::usableRate) == true

/**
 * Single source of truth. Every change is written to SQLite on a background
 * thread, then the in-memory copy is refreshed so all screens update.
 */
class Repository(private val context: Context, private val db: WalletDb) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    init {
        scope.launch {
            mutex.withLock {
                if (db.isEmpty()) seedDefaults()
                reload()
                postDueRecurring()
            }
        }
    }

    fun saveTxn(t: Txn) = write { db.upsertTxn(t) }

    /** A new purchase paid in a foreign currency: saved together with the card's fee, linked to it. */
    fun saveTxnWithFee(t: Txn, feeCents: Long) = write { db.insertWithFee(t, feeCents) }

    /** A new entry saved together with its fee or refund (filled in on the same screen), linked to it. */
    fun saveTxnWithLinked(t: Txn, child: Txn) = write { db.insertWithLinked(t, child) }
    fun saveTxnWithLinked(t: Txn, children: List<Txn>) = write { db.insertWithLinked(t, children) }
    fun deleteTxn(id: Long) = deleteTxns(setOf(id))

    /**
     * Deletes entries. Imported history entries (dated up to their account's balance date) had moved
     * that account's starting balance back when imported; that is undone, so today's balance stays the same.
     */
    fun deleteTxns(ids: Set<Long>) = write {
        val d = _data.value
        // A purchase's fees go with it (they only exist because of it); its refunds stay, unlinked.
        val gone = d.transactions.filter { it.id in ids || (it.link == LinkKind.FEE && it.linkedTo in ids) }
        db.inTransaction { tx ->
            gone.forEach { t ->
                tx.delete("split_parts", "tx_id=?", arrayOf(t.id.toString()))
                tx.delete("category_parts", "tx_id=?", arrayOf(t.id.toString()))
                tx.delete("transactions", "id=?", arrayOf(t.id.toString()))
                tx.execSQL("UPDATE transactions SET linked_to = NULL, link_kind = NULL WHERE linked_to = ?", arrayOf<Any>(t.id))
            }
            d.accounts.forEach { a ->
                val history = gone.filter { it.importRef != null && it.involves(a.id) && it.date <= a.balanceDate }
                if (history.isEmpty()) return@forEach
                val effect = app.wallettracker.domain.Calc.balances(AppData(accounts = listOf(a.copy(startBalance = 0)), transactions = history))[a.id] ?: 0L
                if (effect != 0L) db.shiftStartBalanceIn(tx, a.id, effect)
            }
        }
    }

    fun saveCryptoAccount(a: Account, holdings: List<Holding>) = write {
        db.saveCryptoAccount(a.copy(currency = "EUR", startBalance = 0, foreignFeePct = 0.0), holdings)
    }

    fun updateHoldings(holdings: List<Holding>) = write { db.updateHoldings(holdings) }

    /** Setting a (new) starting balance also sets its date: older bank lines are then treated as history. */
    fun saveAccount(a: Account) = write {
        val old = _data.value.accountById[a.id]
        val today = LocalDate.now().toEpochDay()
        val dated = when {
            old == null || old.startBalance != a.startBalance -> a.copy(balanceDate = today)
            else -> a.copy(balanceDate = old.balanceDate) // renaming etc. keeps the date
        }
        db.upsertAccount(dated)
    }

    // ---------------------------------------------------------------- bank statement import

    data class ImportResult(val imported: Int, val toInbox: Int, val skipped: Int, val historyLines: Int, val balanceMismatch: Boolean)

    /**
     * Saves a reviewed statement in one go:
     * - ready lines become entries (with the bank line id, so they're never imported twice);
     * - lines still needing a decision go to "Da gestire"; unticked/"same entry" lines are remembered as handled;
     * - the user's category choices become rules for next time;
     * - lines up to an account's balance date were already inside its balance, so its starting balance
     *   moves back by their total and today's balance stays the same;
     * - if the bank printed a closing balance and it differs from the app's, that goes to "Da gestire".
     */
    suspend fun applyImport(plan: app.wallettracker.domain.ImportPlan, lines: List<app.wallettracker.domain.ImportLine>): ImportResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val d = _data.value
                var imported = 0; var toInbox = 0; var skipped = 0
                val saved = ArrayList<Txn>()
                db.inTransaction { tx ->
                    for (l in lines) {
                        val handled = !l.include || (l.duplicateOf != null && l.decision == app.wallettracker.domain.Decision.SKIP)
                        when {
                            handled -> { db.insertInboxIn(tx, inboxOf(plan.accountId, l).copy(resolved = true)); skipped++ }
                            app.wallettracker.domain.ImportPlanner.needsAttention(l, d) -> { db.insertInboxIn(tx, inboxOf(plan.accountId, l)); toInbox++ }
                            app.wallettracker.domain.ImportPlanner.sameTransferExists(d.transactions + saved, app.wallettracker.domain.ImportPlanner.toTxn(l, plan.accountId)) -> {
                                // The other bank's statement already recorded this transfer: remember the line, don't save it twice.
                                db.insertInboxIn(tx, inboxOf(plan.accountId, l).copy(resolved = true)); skipped++
                            }
                            else -> {
                                val t = app.wallettracker.domain.ImportPlanner.toTxn(l, plan.accountId, d.platforms)
                                db.upsertTxnIn(tx, t)
                                saved += t
                                imported++
                                if (l.kind != TxKind.TRANSFER && l.categoryId != null) {
                                    db.upsertRuleIn(tx, ImportRule(app.wallettracker.domain.ImportPlanner.key(l.line.description), l.kind, l.categoryId, l.subcategoryId))
                                }
                            }
                        }
                    }
                    keepTodaysBalance(tx, d, saved)
                }
                reload()
                val after = _data.value
                val mismatch = plan.closingBalance != null &&
                    app.wallettracker.domain.Calc.balances(after)[plan.accountId] != plan.closingBalance
                if (mismatch && after.inboxOpen.none { it.type == InboxType.BALANCE && it.accountId == plan.accountId }) {
                    db.inTransaction { tx -> db.insertInboxIn(tx, InboxItem(type = InboxType.BALANCE, accountId = plan.accountId, expected = plan.closingBalance!!, date = plan.lastDate ?: 0)) }
                    reload()
                }
                ImportResult(imported, toInbox, skipped, saved.count { t -> t.involves(plan.accountId) && t.date <= (d.accountById[plan.accountId]?.balanceDate ?: 0) }, mismatch)
            }
        }

    /** For every account touched, entries dated up to its balance date are history: shift its starting balance back. */
    private fun keepTodaysBalance(tx: android.database.sqlite.SQLiteDatabase, d: AppData, saved: List<Txn>) {
        d.accounts.forEach { a ->
            val history = saved.filter { it.involves(a.id) && it.date <= a.balanceDate }
            if (history.isEmpty()) return@forEach
            val effect = app.wallettracker.domain.Calc.balances(AppData(accounts = listOf(a.copy(startBalance = 0)), transactions = history))[a.id] ?: 0L
            if (effect != 0L) db.shiftStartBalanceIn(tx, a.id, -effect)
        }
    }

    private fun inboxOf(accountId: Long, l: app.wallettracker.domain.ImportLine) = InboxItem(
        type = InboxType.IMPORT_LINE, accountId = accountId, date = l.line.date, amount = l.line.amount, description = l.note,
        kind = l.kind, categoryId = l.categoryId, subcategoryId = l.subcategoryId, counterAccountId = l.counterAccountId,
        fee = l.fee, importRef = l.ref, duplicateOf = l.duplicateOf,
    )

    /** "Da gestire": import a waiting line as the user finally decided (today's balance kept for history lines). */
    suspend fun resolveInboxLine(item: InboxItem, t: Txn) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val d = _data.value
            db.inTransaction { tx ->
                if (app.wallettracker.domain.ImportPlanner.sameTransferExists(d.transactions, t)) {
                    // Already recorded from the other bank's statement: just mark the item as handled.
                    tx.execSQL("UPDATE inbox SET resolved = 1 WHERE id = ?", arrayOf(item.id))
                    return@inTransaction
                }
                db.upsertTxnIn(tx, t)
                keepTodaysBalance(tx, d, listOf(t))
                if (t.kind != TxKind.TRANSFER && t.categoryId != null) {
                    db.upsertRuleIn(tx, ImportRule(app.wallettracker.domain.ImportPlanner.key(item.description), t.kind, t.categoryId, t.subcategoryId))
                }
                tx.execSQL("UPDATE inbox SET resolved = 1 WHERE id = ?", arrayOf(item.id))
            }
            reload()
        }
    }

    /** "Da gestire": not needed (kept as handled so the same bank line isn't asked again). */
    fun dismissInbox(item: InboxItem) = write { if (item.type == InboxType.BALANCE) db.deleteInbox(item.id) else db.setInboxResolved(item.id) }

    /** "Da gestire": make the app's balance equal to the bank's (today's balance is then the bank's). */
    fun alignBalance(item: InboxItem) = write {
        val accountId = item.accountId ?: return@write
        val current = app.wallettracker.domain.Calc.balances(_data.value)[accountId] ?: return@write
        db.inTransaction { tx -> db.shiftStartBalanceIn(tx, accountId, item.expected - current, LocalDate.now().toEpochDay()) }
        db.deleteInbox(item.id)
    }
    fun saveCategory(c: Category) = write { db.upsertCategory(c) }
    fun setBudgets(list: List<Budget>) = write { db.setBudgets(list) }
    fun deleteRecurring(id: Long) = write { db.deleteRecurring(id) }

    /** Saves a recurring item and immediately creates any entries already due. */
    fun saveRecurring(r: Recurring) = write {
        val id = db.upsertRecurring(r)
        val saved = r.copy(id = id)
        val (entries, updated) = Recurrence.due(saved, LocalDate.now())
        if (entries.isNotEmpty()) db.postRecurring(entries, listOf(updated))
    }

    /** Saves a rate; one of 0 or less (or not finite) is no rate, so it removes the stored one instead. */
    fun setRate(currency: String, perMain: Double) = setRates(mapOf(currency to perMain))

    /** Saves several rates at once (online update), with [setRate]'s rule for rates of 0 or less. */
    fun setRates(rates: Map<String, Double>) = write {
        val now = System.currentTimeMillis()
        db.inTransaction { tx ->
            rates.forEach { (c, v) ->
                if (usableRate(v)) db.setRateIn(tx, Rate(c, v, now)) else tx.delete("rates", "currency=?", arrayOf(c))
            }
        }
    }

    fun deleteRate(currency: String) = write { db.deleteRate(currency) }

    /** Changes the main currency and re-expresses every rate against the new one. */
    fun setMainCurrency(newMain: String) = write {
        val d = _data.value
        if (newMain == d.mainCurrency) return@write
        val now = System.currentTimeMillis()
        val pivot = d.rates[newMain]?.perMain // old-main units -> newMain units
        db.inTransaction { tx ->
            if (pivot != null && d.keepsRatesOnMainChange(newMain)) {
                d.rates.values.filter { it.currency != newMain }.forEach {
                    db.setRateIn(tx, Rate(it.currency, it.perMain / pivot, now))
                }
                db.setRateIn(tx, Rate(d.mainCurrency, 1.0 / pivot, now))
                tx.delete("rates", "currency=?", arrayOf(newMain))
            } else {
                // The new main currency has no usable rate: the old rates (per old main unit) can't be
                // re-expressed, and kept as they are they would give wrong amounts. All become no rate.
                tx.delete("rates", null, null)
            }
        }
        db.setMeta("main_currency", newMain)
    }

    /** Called when the app comes to the front: adds recurring entries that became due. */
    fun refreshRecurring() = write { /* reload + post happen in write() */ }

    /** Accounts and categories can only be deleted while nothing uses them; otherwise archive them. */
    fun canDeleteAccount(id: Long): Boolean = _data.value.let { d ->
        d.transactions.none { it.involves(id) } && d.recurring.none { it.accountId == id || it.toAccountId == id }
    }

    fun canDeleteCategory(id: Long): Boolean = _data.value.let { d ->
        d.transactions.none { it.categoryId == id } && d.recurring.none { it.categoryId == id }
    }

    /** Turns every archived category back on in one go. */
    fun unarchiveAllCategories() = write { db.writableDatabase.execSQL("UPDATE categories SET archived = 0 WHERE archived = 1") }

    fun saveSubcategory(s: Subcategory) = write { db.upsertSubcategory(s) }

    // ----- savings goals -----
    fun saveGoal(g: Goal) = write { db.upsertGoal(g) }
    fun deleteGoal(id: Long) = write { db.deleteGoal(id) }

    /** Money put aside for (or taken back from) a goal by hand; never below zero. */
    fun addToGoal(id: Long, delta: Long) = write {
        val g = _data.value.goals.firstOrNull { it.id == id } ?: return@write
        db.upsertGoal(g.copy(saved = (g.saved + delta).coerceAtLeast(0)))
    }

    // ----- payment platforms (PayPal, Wise…) -----
    /** Adds a platform right away and returns its id (used from the entry screen). */
    suspend fun addPlatform(name: String): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = _data.value.platforms.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            val id = existing?.id ?: db.upsertPlatform(Platform(name = name.trim(), sort = _data.value.platforms.size))
            reload()
            id
        }
    }

    fun deletePlatform(id: Long) = write { db.deletePlatform(id) }

    // ----- people and their credits/debts -----
    /** Saves a person and returns the id (used on the spot when adding a debt). */
    suspend fun savePerson(p: Person): Long = withContext(Dispatchers.IO) {
        mutex.withLock { val id = db.upsertPerson(p); reload(); id }
    }
    fun deletePerson(id: Long) = write { db.deletePerson(id) }
    fun saveDebt(d: Debt) = write { db.upsertDebt(d) }
    fun deleteDebt(id: Long) = write { db.deleteDebt(id) }

    /**
     * A credit/debt was paid: records [entry] (which repays it), and a debt that had been closed by hand
     * goes back to "open", so the entry is what closes it.
     */
    fun settleDebt(d: Debt, entry: Txn) = write {
        db.upsertTxn(entry.copy(debtId = d.id))
        if (d.closed) db.upsertDebt(d.copy(closed = false))
    }

    // ----- trips -----
    /** Saves a trip and returns its id. */
    suspend fun saveTrip(t: Trip): Long = withContext(Dispatchers.IO) {
        mutex.withLock { val id = db.upsertTrip(t); reload(); id }
    }
    fun deleteTrip(id: Long) = write { db.deleteTrip(id) }
    fun setTrip(ids: Collection<Long>, tripId: Long?) = write { db.setTrip(ids, tripId) }

    // ----- places -----
    fun saveCityPin(p: CityPin) = write { db.upsertCityPin(p) }
    fun setStoreCity(store: String, city: String, country: String, online: Boolean) = write { db.setStoreCity(store, city, country, online) }

    /** Splits a purchase: each person owes their share (person id -> cents). One debt per person, linked to the purchase. */
    fun splitExpense(txnId: Long, shares: Map<Long, Long>, dueDate: Long?) = write {
        val d = _data.value
        val t = d.transactions.firstOrNull { it.id == txnId } ?: return@write
        shares.filterValues { it > 0 }.forEach { (pid, cents) ->
            db.upsertDebt(Debt(personId = pid, direction = DebtDirection.OWED_TO_ME, amount = cents, currency = d.currencyOf(t), note = t.note.trim(), dueDate = dueDate, originTxnId = t.id))
        }
    }

    /** Adds a category right away and returns its id (used from the entry screen's menu). */
    suspend fun addCategory(c: Category): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val id = db.upsertCategory(c.copy(id = 0))
            reload()
            id
        }
    }

    /** Adds a sub-category right away and returns its id. */
    suspend fun addSubcategory(s: Subcategory): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val id = db.upsertSubcategory(s.copy(id = 0))
            reload()
            id
        }
    }

    /** How many entries and recurring items use a sub-category (to warn before deleting it). */
    fun subcategoryUses(id: Long): Int = _data.value.let { d ->
        d.transactions.count { it.subcategoryId == id } + d.recurring.count { it.subcategoryId == id }
    }

    /** Deletes a sub-category; what used it moves to the given category/sub-category (default: same category, none). */
    fun deleteSubcategory(id: Long, toCategoryId: Long? = null, toSubcategoryId: Long? = null) =
        write { db.deleteSubcategory(id, toCategoryId, toSubcategoryId) }

    fun deleteAccount(id: Long) = write { if (canDeleteAccount(id)) db.deleteAccount(id) }
    fun deleteCategory(id: Long) = write { if (canDeleteCategory(id)) db.deleteCategory(id) }

    /** Replaces everything (backup import). */
    suspend fun replaceAll(newData: AppData) = withContext(Dispatchers.IO) {
        mutex.withLock {
            db.replaceAll(newData)
            reload()
        }
    }

    /** Saves the first-launch setup atomically, mapping the temporary (negative) ids to real ones. */
    suspend fun applySetup(plan: SetupPlan) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _data.value
            db.inTransaction { tx ->
                db.setMeta("main_currency", plan.mainCurrency)
                tx.delete("rates", null, null)
                plan.rates.forEach { (cur, r) -> db.setRateIn(tx, Rate(cur, r, System.currentTimeMillis())) }

                val keep = plan.accounts.map { it.id }.filter { it > 0 }.toSet()
                current.accounts.filter { it.id !in keep }.forEach { tx.delete("accounts", "id=?", arrayOf(it.id.toString())) }
                val accountIds = HashMap<Long, Long>()
                val today = LocalDate.now().toEpochDay()
                plan.accounts.forEachIndexed { i, a -> accountIds[a.id] = db.upsertAccountIn(tx, a.copy(sort = i, balanceDate = today)) }

                current.categories.filter { it.id in plan.archivedCategoryIds }.forEach { db.upsertCategoryIn(tx, it.copy(archived = true)) }
                val categoryIds = HashMap<Long, Long>()
                plan.newCategories.forEachIndexed { i, c ->
                    categoryIds[c.id] = db.upsertCategoryIn(tx, c.copy(id = 0, sort = current.categories.size + i))
                }
                fun acc(id: Long?) = id?.let { accountIds[it] ?: it }
                fun cat(id: Long?) = id?.let { categoryIds[it] ?: it }

                plan.recurring.forEach { r ->
                    db.upsertRecurringIn(tx, r.copy(id = 0, accountId = acc(r.accountId), toAccountId = acc(r.toAccountId), categoryId = cat(r.categoryId)))
                }
                tx.delete("budgets", null, null)
                plan.budgets.filter { it.amount > 0 }.forEach { b ->
                    tx.insertOrThrow("budgets", null, android.content.ContentValues().apply {
                        put("category_id", cat(b.categoryId)); put("amount", b.amount)
                    })
                }
                // Payment platforms chosen in the setup (PayPal, Wise…).
                plan.platforms.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.forEachIndexed { i, name ->
                    if (current.platforms.none { it.name.equals(name, ignoreCase = true) }) db.upsertPlatform(Platform(name = name.trim(), sort = current.platforms.size + i))
                }
            }
            reload()
            postDueRecurring()
        }
    }

    private fun write(block: () -> Unit) {
        scope.launch {
            mutex.withLock {
                block()
                reload()
                postDueRecurring()
            }
        }
    }

    private fun reload() {
        _data.value = db.loadAll()
    }

    /** Creates entries for every recurring item whose date has come. */
    private fun postDueRecurring() {
        val today = LocalDate.now()
        val results = _data.value.recurring.map { Recurrence.due(it, today) }.filter { it.first.isNotEmpty() }
        if (results.isEmpty()) return
        db.postRecurring(results.flatMap { it.first }, results.map { it.second })
        reload()
    }

    private fun seedDefaults() {
        val accounts = listOf(
            Triple(R.string.default_account_bank, AccountType.BANK, 0),
            Triple(R.string.default_account_card, AccountType.CARD, 1),
            Triple(R.string.default_account_cash, AccountType.CASH, 2),
        )
        val main = Currencies.guessMain()
        db.setMeta("main_currency", main)
        accounts.forEach { (res, type, i) ->
            db.upsertAccount(
                Account(
                    name = context.getString(res), currency = main, color = Defaults.accountColors[i].toInt(), sort = i, type = type,
                    balanceDate = LocalDate.now().toEpochDay(),
                )
            )
        }
        Defaults.categories.forEachIndexed { i, c ->
            db.upsertCategory(Category(kind = c.kind, key = c.key, icon = c.icon, color = c.color.toInt(), sort = i))
        }
        db.inTransaction { db.seedSubcategories(it) }
    }
}

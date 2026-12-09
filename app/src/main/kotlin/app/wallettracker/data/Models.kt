package app.wallettracker.data

import app.wallettracker.domain.Fx

/** What an entry is. */
enum class TxKind { EXPENSE, INCOME, TRANSFER }

/** Categories belong either to expenses or to income. Transfers have no category. */
enum class CategoryKind { EXPENSE, INCOME }

/** Kind of account; only changes the icon. */
enum class AccountType { BANK, CARD, CREDIT_CARD, CASH, SAVINGS, OTHER, CRYPTO }

/** How often a recurring entry repeats. */
enum class Frequency { WEEKLY, MONTHLY, YEARLY }

/** All money values are whole cents (Long) to avoid rounding errors. */
data class Account(
    val id: Long = 0,
    val name: String,
    val currency: String = "EUR",
    val startBalance: Long = 0,
    val color: Int,
    val sort: Int = 0,
    val archived: Boolean = false,
    val type: AccountType = AccountType.BANK,
    /**
     * Day the starting balance was last set (setup, edit, "correct today's balance").
     * Bank lines imported up to this day are history already included in it, so importing them
     * moves the starting balance back instead of changing today's balance.
     */
    val balanceDate: Long = 0,
    /**
     * The bank's fee on payments in a foreign currency, in percent (e.g. 1.0); 0 = none. Only when set,
     * a new expense paid with this account offers "Pagato in valuta estera", which adds the fee by itself.
     */
    val foreignFeePct: Double = 0.0,
) {
    val isCrypto: Boolean get() = type == AccountType.CRYPTO
}

data class Holding(
    val accountId: Long,
    val symbol: String,
    val amount: String,
    val priceEur: String? = null,
    val pricedAt: Long = 0,
    val priceSource: String? = null,
) {
    val priceTyped: Boolean get() = priceEur != null && priceSource == null
    val inDownloadList: Boolean get() = symbol in CryptoPrices.coins
    val downloadable: Boolean get() = !priceTyped && inDownloadList

    val valueCents: Long?
        get() {
            val a = amount.toBigDecimalOrNull() ?: return null
            val p = priceEur?.toBigDecimalOrNull() ?: return null
            return a.multiply(p).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        }
}

/** Learned from the user's choices during imports: a shop/description key → what it is. */
data class ImportRule(val key: String, val kind: TxKind, val categoryId: Long?, val subcategoryId: Long?)

/** Something waiting for the user's decision ("Da gestire"). */
data class InboxItem(
    val id: Long = 0,
    val type: InboxType,
    val createdAt: Long = 0,
    val accountId: Long? = null,
    // IMPORT_LINE: the bank line and the app's suggestion
    val date: Long = 0,
    val amount: Long = 0,
    val description: String = "",
    val kind: TxKind = TxKind.EXPENSE,
    val categoryId: Long? = null,
    val subcategoryId: Long? = null,
    val counterAccountId: Long? = null,
    val fee: Long = 0,
    val importRef: String? = null,
    /** An entry already in the app that may be the same movement. */
    val duplicateOf: Long? = null,
    /** BALANCE: the bank's balance. */
    val expected: Long = 0,
    /** Done (kept so the same bank line is never asked again). */
    val resolved: Boolean = false,
)

enum class InboxType { IMPORT_LINE, BALANCE }

data class Category(
    val id: Long = 0,
    val kind: CategoryKind,
    /** Built-in categories carry a key so their name can be translated. */
    val key: String? = null,
    /** A custom name. When blank, the translated built-in name is shown. */
    val name: String = "",
    val icon: String,
    val color: Int,
    val sort: Int = 0,
    val archived: Boolean = false,
    /** The custom name in each app language ("it", "en"), filled by the translator; editable. */
    val names: Map<String, String> = emptyMap(),
)

/**
 * A sub-category inside a category (e.g. Trasporti › 🚕 Uber). Name, emoji and colour are editable;
 * [color] null = use the category's colour.
 */
data class Subcategory(
    val id: Long = 0,
    val categoryId: Long,
    val name: String,
    val sort: Int = 0,
    val emoji: String = "",
    val color: Int? = null,
    /** Icon (same set and style as categories); blank = the category's icon. */
    val icon: String = "",
    /** The name in each app language ("it", "en"); [name] is kept as typed. */
    val names: Map<String, String> = emptyMap(),
)

/** Someone in the app's own address book ("rubrica"): people who owe you, or you owe. */
data class Person(
    val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val note: String = "",
    val createdAt: Long = 0,
)

enum class DebtDirection { OWED_TO_ME, I_OWE }

/**
 * Money someone owes the user ([DebtDirection.OWED_TO_ME]) or the user owes someone. What's still due is
 * [amount] minus the entries that repay it (entries with this [id] as their debtId), so logging the
 * repayment closes it by itself, and deleting that entry reopens it. [closed] = settled by hand.
 */
data class Debt(
    val id: Long = 0,
    val personId: Long,
    val direction: DebtDirection,
    val amount: Long,
    val currency: String,
    val note: String = "",
    val dueDate: Long? = null,
    /** The purchase it comes from (e.g. a dinner split with friends). */
    val originTxnId: Long? = null,
    val createdAt: Long = 0,
    val closed: Boolean = false,
)

/** Order of categories and sub-categories in lists and menus (the user chooses). */
enum class CategorySort { MOST_USED, AZ, ZA, NEWEST, OLDEST }

/** Panels of the Home screen, in the user's order (Settings → Home). */
enum class HomeSection { BALANCE, MONTH, BUDGET, GOALS, DEBTS, ACCOUNTS, UPCOMING, RECENT }

/** What a line of an entry row can show (the user chooses, Settings → Entries). */
enum class RowField { CATEGORY, SUBCATEGORY, NOTE, PLACE, NONE }

/** How an entry belongs to another one. */
enum class LinkKind { FEE, REFUND }

/**
 * A payment platform used only to pass money on (PayPal, Wise, Satispay…): the money really comes
 * from an account, the platform is just how it was paid.
 */
data class Platform(val id: Long = 0, val name: String, val sort: Int = 0)

/** One account's share of a split entry. */
data class SplitPart(val accountId: Long, val amount: Long)

/**
 * One category's share of a bill divided into categories (e.g. a club: ticket, drinks, food), in the
 * entry's currency. The shares add up to the entry's amount; charts and budgets count each one apart.
 */
data class CatPart(val categoryId: Long, val subcategoryId: Long?, val amount: Long)

/**
 * A trip or holiday: its entries ([Txn.tripId]) get their own list and summary. [budget] is the total
 * limit and [limits] the limit of each category (category id → amount), both in [currency] cents (0 = none).
 * [city]/[country] are where it is (optional).
 */
data class Trip(
    val id: Long = 0,
    val name: String,
    val startDate: Long,
    val endDate: Long,
    val city: String = "",
    val country: String = "",
    val currency: String,
    val budget: Long = 0,
    val limits: Map<Long, Long> = emptyMap(),
    val note: String = "",
    val createdAt: Long = 0,
) {
    fun covers(day: Long): Boolean = day in startDate..endDate
    val days: Long get() = (endDate - startDate + 1).coerceAtLeast(1)
}

/** Where a city typed by hand is on the map, when the built-in world list doesn't know it. */
data class CityPin(val city: String, val country: String, val lat: Double, val lon: Double)

data class Txn(
    val id: Long = 0,
    val kind: TxKind,
    /** Day of the entry, as LocalDate.toEpochDay(). */
    val date: Long,
    /** Total amount, always positive, in the currency of the account used. */
    val amount: Long,
    val categoryId: Long? = null,
    /** The account used. Null when the entry is split across accounts. */
    val accountId: Long? = null,
    /** Transfers only: the receiving account. */
    val toAccountId: Long? = null,
    /** Transfers only: amount received when it differs (other currency). Null = same as amount. */
    val amountIn: Long? = null,
    /** Transfers only: fee paid by the sending account. Counts as spending. */
    val fee: Long = 0,
    val note: String = "",
    val createdAt: Long = 0,
    val splits: List<SplitPart> = emptyList(),
    /** Set when the entry was created automatically from a recurring entry. */
    val recurringId: Long? = null,
    /** Optional sub-category of [categoryId]. Entries from before sub-categories have none. */
    val subcategoryId: Long? = null,
    /** Set when the entry came from a bank statement: the bank line's id, so it's never imported twice. */
    val importRef: String? = null,
    /** The store (shop, bar, website…) where it was bought ("" = not given). Its city is [city]. */
    val place: String = "",
    /** This entry is a fee or a refund belonging to another entry (its id), e.g. the bank's 1% on a purchase abroad. */
    val linkedTo: Long? = null,
    val link: LinkKind? = null,
    /** Paid through a platform (PayPal, Wise…) that only passes the money on from [accountId]. */
    val viaId: Long? = null,
    /** This entry repays a debt (someone paying the user back, or the user paying someone back). */
    val debtId: Long? = null,
    /** The city, as typed (suggested from the world list or the user's own cities); "" = not given. */
    val city: String = "",
    /** ISO country code of [city] ("BR", "IT"); "" = not given. */
    val country: String = "",
    /** Bought online (a website or an app): no city. */
    val online: Boolean = false,
    /** The trip it belongs to. */
    val tripId: Long? = null,
    /** A bill divided into categories: each category's share ([categoryId] is the first one's). */
    val parts: List<CatPart> = emptyList(),
) {
    val isSplit: Boolean get() = splits.isNotEmpty()
    val hasParts: Boolean get() = parts.size > 1
    val received: Long get() = amountIn ?: amount

    /** True if the entry touches the given account in any way. */
    fun involves(accountId: Long): Boolean =
        this.accountId == accountId || toAccountId == accountId || splits.any { it.accountId == accountId }
}

/** Exchange rate: 1 unit of the main currency = [perMain] units of [currency]. Entered by the user. */
data class Rate(val currency: String, val perMain: Double, val updatedAt: Long = 0)

/**
 * Monthly spending limit, in the main currency.
 * categoryId null = limit on all spending; subcategoryId set = limit on that sub-category only.
 */
data class Budget(val categoryId: Long?, val amount: Long, val subcategoryId: Long? = null)

/** A bill or income that repeats; the app adds it as an entry on each due date. */
data class Recurring(
    val id: Long = 0,
    val kind: TxKind,
    val amount: Long,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val fee: Long = 0,
    val note: String = "",
    val frequency: Frequency = Frequency.MONTHLY,
    /** First occurrence; also fixes the day of the month/week. */
    val startDate: Long,
    /** Next date an entry will be created. */
    val nextDate: Long = startDate,
    val active: Boolean = true,
    val subcategoryId: Long? = null,
)

/**
 * A savings goal, e.g. "New headphones: 300 €". Progress is either money put aside by hand
 * ([saved]) or, when [accountId] is set, that account's balance (the goal then uses its currency).
 */
data class Goal(
    val id: Long = 0,
    val name: String,
    /** Amount to reach, in [currency] cents. */
    val target: Long,
    val currency: String,
    /** Put aside by hand (used when no account is linked). */
    val saved: Long = 0,
    val accountId: Long? = null,
    /** Optional day to reach it by (epoch day). */
    val deadline: Long? = null,
    val color: Int,
    val sort: Int = 0,
    val createdAt: Long = 0,
)

/** Everything the app shows, held in memory and refreshed after every change. */
data class AppData(
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    /** Newest first. */
    val transactions: List<Txn> = emptyList(),
    val mainCurrency: String = "EUR",
    val rates: Map<String, Rate> = emptyMap(),
    val budgets: List<Budget> = emptyList(),
    val recurring: List<Recurring> = emptyList(),
    val loaded: Boolean = false,
    val subcategories: List<Subcategory> = emptyList(),
    val importRules: List<ImportRule> = emptyList(),
    val inbox: List<InboxItem> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val platforms: List<Platform> = emptyList(),
    val people: List<Person> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val cityPins: List<CityPin> = emptyList(),
    val holdings: List<Holding> = emptyList(),
) {
    val holdingsOf: Map<Long, List<Holding>> by lazy { holdings.groupBy { it.accountId } }
    val cryptoIds: Set<Long> by lazy { accounts.filter { it.isCrypto }.map { it.id }.toSet() }
    val moneyAccounts: List<Account> by lazy { activeAccounts.filter { !it.isCrypto } }

    val personById: Map<Long, Person> by lazy { people.associateBy { it.id } }
    val tripById: Map<Long, Trip> by lazy { trips.associateBy { it.id } }

    /** The trip going on on [day] (the most recently started one if they overlap), or null. */
    fun tripOn(day: Long): Trip? = trips.filter { it.covers(day) }.maxByOrNull { it.startDate }

    /** Already repaid on a debt, in its currency: the entries that repay it. */
    fun debtPaid(d: Debt): Long = transactions.filter { it.debtId == d.id }.sumOf { t ->
        val cur = currencyOf(t)
        if (cur == d.currency) t.amount else fx.fromMain(fx.toMain(t.amount, cur), d.currency)
    }
    fun debtRemaining(d: Debt): Long = (d.amount - debtPaid(d)).coerceAtLeast(0)
    /** Debts still open: not settled by hand and not fully repaid. */
    val openDebts: List<Debt> by lazy { debts.filter { !it.closed && debtRemaining(it) > 0 } }

    /**
     * "Most used" score of each category / sub-category, following current habits (the user's choice):
     * entries of the last 3 months count first; all-time use only breaks ties.
     */
    val categoryUses: Map<Long, Int> by lazy { usesScore { it.categoryId } }
    val subcategoryUses: Map<Long, Int> by lazy { usesScore { it.subcategoryId } }

    private fun usesScore(key: (Txn) -> Long?): Map<Long, Int> {
        val since = java.time.LocalDate.now().minusMonths(3).toEpochDay()
        val all = transactions.mapNotNull(key).groupingBy { it }.eachCount()
        val recent = transactions.filter { it.date >= since }.mapNotNull(key).groupingBy { it }.eachCount()
        return all.mapValues { (k, n) -> (recent[k] ?: 0) * 10_000 + minOf(n, 9_999) }
    }
    /** Items still waiting for the user. */
    val inboxOpen: List<InboxItem> by lazy { inbox.filter { !it.resolved } }
    val platformById: Map<Long, Platform> by lazy { platforms.associateBy { it.id } }
    val txnById: Map<Long, Txn> by lazy { transactions.associateBy { it.id } }
    /** Fees and refunds linked to each entry (entry id -> its linked entries). */
    val linkedTo: Map<Long, List<Txn>> by lazy { transactions.filter { it.linkedTo != null }.groupBy { it.linkedTo!! } }
    val accountById: Map<Long, Account> by lazy { accounts.associateBy { it.id } }
    val categoryById: Map<Long, Category> by lazy { categories.associateBy { it.id } }
    val subcategoryById: Map<Long, Subcategory> by lazy { subcategories.associateBy { it.id } }

    /** Sub-categories of a category, alphabetical. */
    fun subsOf(categoryId: Long?): List<Subcategory> =
        if (categoryId == null) emptyList()
        else subcategories.filter { it.categoryId == categoryId }.sortedBy { it.name.lowercase() }
    val activeAccounts: List<Account> by lazy { accounts.filter { !it.archived } }
    val fx: Fx by lazy { Fx(mainCurrency, rates) }

    /** Currency of an entry = currency of the account it used. */
    fun currencyOf(t: Txn): String {
        val id = t.accountId ?: t.splits.firstOrNull()?.accountId
        val side = if (id in cryptoIds && t.toAccountId != null) t.toAccountId else id
        return side?.let { accountById[it]?.currency } ?: mainCurrency
    }

    /** Currencies used by accounts that have no exchange rate yet. */
    val missingRates: List<String> by lazy {
        accounts.map { it.currency }.distinct().filter { !fx.hasRate(it) }
    }
}

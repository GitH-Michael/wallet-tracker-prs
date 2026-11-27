package app.wallettracker.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.wallettracker.R
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.BackupFrequency
import app.wallettracker.data.Budget
import app.wallettracker.data.Category
import app.wallettracker.data.Recurring
import app.wallettracker.data.SetupPlan
import app.wallettracker.domain.Money
import kotlin.math.roundToLong

/** An account being set up during the first launch. Negative id = new account. */
class DraftAccount(val id: Long, name: String, currency: String, type: AccountType, val color: Int) {
    var name by mutableStateOf(name)
    var currency by mutableStateOf(currency)
    var type by mutableStateOf(type)
    var balance by mutableStateOf("")
}

enum class BudgetMode { NONE, TOTAL, PER_CATEGORY }

/**
 * Everything chosen in the first-launch setup. Lives in the ViewModel so it survives
 * screen rotation; nothing is saved until the last step.
 */
class SetupState {
    var initialized = false
        private set

    var mainCurrency by mutableStateOf("EUR")
        private set
    var hasOtherCurrencies by mutableStateOf<Boolean?>(null)
    val otherCurrencies = mutableStateListOf<String>()
    val rateTexts = mutableStateMapOf<String, String>()

    val accounts = mutableStateListOf<DraftAccount>()
    private var nextTempId = -1L
    fun newTempId(): Long = nextTempId--

    val disabledCategories = mutableStateListOf<Long>()
    val newCategories = mutableStateListOf<Category>()

    /** Pays through PayPal, Wise… without keeping money there (null = not answered). */
    var usesPlatforms by mutableStateOf<Boolean?>(null)
    val platforms = mutableStateListOf<String>()

    var hasRecurring by mutableStateOf<Boolean?>(null)
    val recurring = mutableStateListOf<Recurring>()

    var budgetMode by mutableStateOf<BudgetMode?>(null)
    var budgetTotal by mutableStateOf("")
    val budgetByCategory = mutableStateMapOf<Long, String>()

    var wantLock by mutableStateOf<Boolean?>(null)
    var pin by mutableStateOf<String?>(null)
    var biometric by mutableStateOf(false)
    var startHidden by mutableStateOf(false)

    var wantBackup by mutableStateOf<Boolean?>(null)
    var backupUri by mutableStateOf<String?>(null)
    var backupFrequency by mutableStateOf(BackupFrequency.WEEKLY)

    /** Fills the drafts from the starting data, with account names in the current language. */
    fun init(data: AppData, ctx: Context) {
        if (initialized || !data.loaded) return
        mainCurrency = data.mainCurrency
        val names = listOf(R.string.default_account_bank, R.string.default_account_card, R.string.default_account_cash)
        accounts.clear()
        data.accounts.forEachIndexed { i, a ->
            accounts += DraftAccount(a.id, names.getOrNull(i)?.let { ctx.getString(it) } ?: a.name, a.currency, a.type, a.color)
        }
        initialized = true
    }

    /** Re-labels the accounts that used the old main currency. */
    fun changeMainCurrency(code: String) {
        val old = mainCurrency
        mainCurrency = code
        otherCurrencies.remove(code)
        rateTexts.remove(code)
        accounts.filter { it.currency == old }.forEach { it.currency = code }
    }

    fun addOtherCurrency(code: String) {
        if (code != mainCurrency && code !in otherCurrencies) otherCurrencies += code
    }

    fun removeOtherCurrency(code: String) {
        otherCurrencies.remove(code)
        rateTexts.remove(code)
        accounts.filter { it.currency == code }.forEach { it.currency = mainCurrency }
    }

    /** Currencies the accounts may use. */
    val currencies: List<String> get() = listOf(mainCurrency) + if (hasOtherCurrencies == true) otherCurrencies else emptyList()

    fun rate(code: String): Double? = if (code == mainCurrency) 1.0 else parseRate(rateTexts[code] ?: "")

    fun ratesValid(): Boolean = hasOtherCurrencies != true || otherCurrencies.all { rate(it) != null }

    fun draftAccounts(): List<Account> = accounts.map { d ->
        Account(id = d.id, name = d.name.trim(), currency = d.currency, startBalance = Money.parseSigned(d.balance) ?: 0L, color = d.color, type = d.type)
    }

    fun activeCategories(data: AppData): List<Category> =
        data.categories.filter { it.id !in disabledCategories && !it.archived } + newCategories

    /** Today's total, converted to the main currency. */
    fun totalInMain(): Long = draftAccounts().sumOf { a ->
        val r = rate(a.currency) ?: 1.0
        (a.startBalance / r).roundToLong()
    }

    fun budgets(): List<Budget> = when (budgetMode) {
        BudgetMode.TOTAL -> listOfNotNull(Money.parse(budgetTotal)?.takeIf { it > 0 }?.let { Budget(null, it) })
        BudgetMode.PER_CATEGORY -> budgetByCategory.mapNotNull { (id, t) -> Money.parse(t)?.takeIf { it > 0 }?.let { Budget(id, it) } }
        else -> emptyList()
    }

    fun toPlan(): SetupPlan {
        val accountIds = accounts.map { it.id }.toSet()
        val newCatIds = newCategories.map { it.id }.toSet()
        fun catOk(id: Long?) = id == null || id > 0 || id in newCatIds
        // Drop anything that points to an account or category removed after it was added.
        val rec = (if (hasRecurring == true) recurring.toList() else emptyList()).filter { r ->
            r.accountId in accountIds && (r.toAccountId == null || r.toAccountId in accountIds) && catOk(r.categoryId)
        }
        return SetupPlan(
            mainCurrency = mainCurrency,
            rates = if (hasOtherCurrencies == true) otherCurrencies.associateWith { rate(it) ?: 1.0 } else emptyMap(),
            accounts = draftAccounts(),
            archivedCategoryIds = disabledCategories.toSet(),
            newCategories = newCategories.toList(),
            recurring = rec,
            budgets = budgets().filter { catOk(it.categoryId) },
            platforms = if (usesPlatforms == true) platforms.toList() else emptyList(),
        )
    }
}

package app.wallettracker.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.wallettracker.R
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.Category
import app.wallettracker.data.Frequency
import app.wallettracker.data.TxKind
import app.wallettracker.domain.FEES_ID
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.domain.UNCATEGORIZED_ID
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Translated names of the built-in categories. */
private val categoryNameRes = mapOf(
    "food" to R.string.cat_food,
    "groceries" to R.string.cat_groceries,
    "household" to R.string.cat_household,
    "rent" to R.string.cat_rent,
    "bills" to R.string.cat_bills,
    "transport" to R.string.cat_transport,
    "health" to R.string.cat_health,
    "personal_care" to R.string.cat_personal_care,
    "clothing" to R.string.cat_clothing,
    "education" to R.string.cat_education,
    "subscriptions" to R.string.cat_subscriptions,
    "leisure" to R.string.cat_leisure,
    "sport" to R.string.cat_sport,
    "travel" to R.string.cat_travel,
    "gifts" to R.string.cat_gifts,
    "loans" to R.string.cat_loans,
    "unexpected" to R.string.cat_unexpected,
    "sent" to R.string.cat_sent,
    "misc" to R.string.cat_misc,
    "salary" to R.string.cat_salary,
    "side_work" to R.string.cat_side_work,
    "tips" to R.string.cat_tips,
    "sales" to R.string.cat_sales,
    "refunds" to R.string.cat_refunds,
    "investments" to R.string.cat_investments,
    "gifts_in" to R.string.cat_gifts_in,
    "other_income" to R.string.cat_other_income,
)

/** The translated default name of a built-in category, or null for custom ones. */
fun Category.defaultName(ctx: Context): String? = key?.let { categoryNameRes[it] }?.let { ctx.getString(it) }

/** The app's language for names: "it" or "en" (anything else shows English). */
fun appLanguage(ctx: Context): String = if (ctx.resources.configuration.locales[0].language == "it") "it" else "en"

/** Built-in: translated by the app. Custom: the name in the app's language (translated when it was made), else as typed. */
fun Category.displayName(ctx: Context): String =
    if (name.isBlank()) defaultName(ctx) ?: ctx.getString(R.string.uncategorized)
    else names[appLanguage(ctx)]?.takeIf { it.isNotBlank() } ?: name

@Composable
fun Category.displayName(): String = displayName(LocalContext.current)

/** A sub-category's name in the app's language (translated when it was made, editable), else as typed. */
fun app.wallettracker.data.Subcategory.label(ctx: Context): String = names[appLanguage(ctx)]?.takeIf { it.isNotBlank() } ?: name

@Composable
fun app.wallettracker.data.Subcategory.label(): String = label(LocalContext.current)

/** Every name it has (as typed + each language), for searching. */
fun app.wallettracker.data.Subcategory.allNames(): List<String> = (listOf(name) + names.values).distinct()

/** Name for a chart slice id, which may be a pseudo-category. */
fun categoryLabel(ctx: Context, data: AppData, id: Long): String = when (id) {
    FEES_ID -> ctx.getString(R.string.fees)
    UNCATEGORIZED_ID -> ctx.getString(R.string.uncategorized)
    else -> data.categoryById[id]?.displayName(ctx) ?: ctx.getString(R.string.uncategorized)
}

fun accountTypeLabel(ctx: Context, type: AccountType): String = ctx.getString(
    when (type) {
        AccountType.BANK -> R.string.type_bank
        AccountType.CARD -> R.string.type_card
        AccountType.CREDIT_CARD -> R.string.type_credit_card
        AccountType.CASH -> R.string.type_cash
        AccountType.SAVINGS -> R.string.type_savings
        AccountType.OTHER -> R.string.type_other
        AccountType.CRYPTO -> R.string.type_crypto
    }
)

fun frequencyLabel(ctx: Context, f: Frequency): String = ctx.getString(
    when (f) {
        Frequency.WEEKLY -> R.string.freq_weekly
        Frequency.MONTHLY -> R.string.freq_monthly
        Frequency.YEARLY -> R.string.freq_yearly
    }
)

fun kindLabel(ctx: Context, kind: TxKind): String = ctx.getString(
    when (kind) {
        TxKind.EXPENSE -> R.string.kind_expense
        TxKind.INCOME -> R.string.kind_income
        TxKind.TRANSFER -> R.string.kind_transfer
    }
)

object Dates {
    private fun locale() = Locale.getDefault()

    private fun String.capitalized(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale()) else it.toString() }

    /** "Oggi", "Ieri", "Lunedì 16 novembre" (+ year when not the current one). */
    fun dayHeader(ctx: Context, epochDay: Long, today: LocalDate = LocalDate.now()): String {
        val d = LocalDate.ofEpochDay(epochDay)
        return when (d) {
            today -> ctx.getString(R.string.today)
            today.minusDays(1) -> ctx.getString(R.string.yesterday)
            else -> {
                val pattern = if (d.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"
                d.format(DateTimeFormatter.ofPattern(pattern, locale())).capitalized()
            }
        }
    }

    /** "16 nov 2026". */
    fun short(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", locale()))

    fun periodLabel(ctx: Context, p: Period): String = when (p.type) {
        PeriodType.WEEK -> {
            val s = p.start!!
            val e = p.end!!
            val f = DateTimeFormatter.ofPattern("d MMM", locale())
            "${s.format(f)} – ${e.format(f)} ${e.year}"
        }
        PeriodType.MONTH -> p.anchor.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale())).capitalized()
        PeriodType.YEAR -> p.anchor.year.toString()
        PeriodType.ALL -> ctx.getString(R.string.period_all_time)
    }

    fun narrowDay(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.NARROW, locale())
    fun narrowMonth(d: LocalDate): String = d.month.getDisplayName(TextStyle.NARROW, locale())
    fun shortMonth(d: LocalDate): String = d.month.getDisplayName(TextStyle.SHORT, locale()).capitalized()
}

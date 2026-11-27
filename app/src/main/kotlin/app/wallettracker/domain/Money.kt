package app.wallettracker.domain

import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Formatting and parsing of money amounts stored as whole cents. */
object Money {

    /** e.g. 123456 cents, EUR, Italian -> "1.234,56 €". */
    fun format(cents: Long, currency: String, locale: Locale = Locale.getDefault()): String {
        val nf = NumberFormat.getCurrencyInstance(locale)
        runCatching { nf.currency = Currency.getInstance(currency) }
        nf.minimumFractionDigits = 2
        nf.maximumFractionDigits = 2
        return nf.format(BigDecimal.valueOf(cents, 2))
    }

    /** Privacy mode: every digit becomes a dot, so the shape stays but the value is hidden. */
    fun mask(formatted: String): String = formatted.replace(Regex("\\d"), "•")

    /** What the amount field accepts while typing: digits, one separator, at most 2 decimals. */
    private val inputPattern = Regex("^\\d{0,9}([.,]\\d{0,2})?$")

    fun isValidInput(text: String): Boolean = inputPattern.matches(text)

    /** "12,5" / "12.50" -> 1250. Blank or invalid -> null. */
    fun parse(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty() || !isValidInput(t) || t == "." || t == ",") return null
        return runCatching {
            BigDecimal(t.replace(',', '.')).movePointRight(2).longValueExact()
        }.getOrNull()
    }

    /** Same as the amount field, but a leading minus is allowed (e.g. a credit card balance). */
    private val signedPattern = Regex("^-?\\d{0,9}([.,]\\d{0,2})?$")

    fun isValidSignedInput(text: String): Boolean = signedPattern.matches(text)

    /** "-12,5" -> -1250. Blank -> 0. Invalid -> null. */
    fun parseSigned(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty() || t == "-") return 0L
        if (!isValidSignedInput(t)) return null
        val negative = t.startsWith("-")
        val abs = parse(t.removePrefix("-")) ?: return if (t.removePrefix("-").isEmpty()) 0L else null
        return if (negative) -abs else abs
    }

    /** 1250 -> "12,50" (locale decimal separator), for pre-filling the amount field. Negative values keep their minus. */
    fun toInput(cents: Long, locale: Locale = Locale.getDefault()): String {
        if (cents == 0L) return ""
        if (cents < 0) return "-" + toInput(-cents, locale)
        val sep = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val plain = BigDecimal.valueOf(cents, 2).toPlainString()
        val trimmed = if (plain.endsWith(".00")) plain.dropLast(3) else plain
        return trimmed.replace('.', sep)
    }

    fun symbol(currency: String, locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(currency).getSymbol(locale) }.getOrDefault(currency)

    fun isValidCurrency(code: String): Boolean =
        code.length == 3 && runCatching { Currency.getInstance(code.uppercase()) }.isSuccess
}

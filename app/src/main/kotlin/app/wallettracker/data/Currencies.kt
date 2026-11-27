package app.wallettracker.data

import java.util.Currency
import java.util.Locale

/** The currencies offered in pickers, with the country used for the flag. Most common first. */
object Currencies {
    data class Info(val code: String, val country: String)

    private val top = listOf(
        Info("EUR", "EU"), Info("USD", "US"), Info("GBP", "GB"), Info("CNY", "CN"), Info("BRL", "BR"),
        Info("JPY", "JP"), Info("CHF", "CH"), Info("CAD", "CA"), Info("AUD", "AU"),
    )

    private val others = listOf(
        Info("AED", "AE"), Info("ARS", "AR"), Info("CLP", "CL"), Info("COP", "CO"), Info("CZK", "CZ"),
        Info("DKK", "DK"), Info("EGP", "EG"), Info("HKD", "HK"), Info("HUF", "HU"), Info("IDR", "ID"),
        Info("ILS", "IL"), Info("INR", "IN"), Info("KRW", "KR"), Info("MAD", "MA"), Info("MXN", "MX"),
        Info("MYR", "MY"), Info("NOK", "NO"), Info("NZD", "NZ"), Info("PEN", "PE"), Info("PHP", "PH"),
        Info("PLN", "PL"), Info("PYG", "PY"), Info("RON", "RO"), Info("SAR", "SA"), Info("SEK", "SE"),
        Info("SGD", "SG"), Info("THB", "TH"), Info("TRY", "TR"), Info("TWD", "TW"), Info("UAH", "UA"),
        Info("UYU", "UY"), Info("VND", "VN"), Info("ZAR", "ZA"),
    )

    val all: List<Info> = top + others
    val topCodes: Set<String> = top.map { it.code }.toSet()
    private val byCode = all.associateBy { it.code }

    /** Flag emoji built from the country code (e.g. "BR" -> 🇧🇷). */
    fun flag(code: String): String {
        val country = byCode[code]?.country ?: return "💱"
        return country.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }

    /** "Real brasiliano" / "Brazilian Real", in the phone's language. */
    fun name(code: String, locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrDefault(code)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

    /** Best guess for the main currency: the phone's country currency if we offer it, else EUR. */
    fun guessMain(locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(locale).currencyCode }.getOrNull()?.takeIf { it in byCode } ?: "EUR"
}

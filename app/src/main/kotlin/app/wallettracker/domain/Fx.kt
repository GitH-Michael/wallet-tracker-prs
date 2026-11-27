package app.wallettracker.domain

import app.wallettracker.data.Rate
import kotlin.math.roundToLong

/**
 * Converts amounts to the main currency using the rates the user entered.
 * A currency without a rate is counted 1:1 (the UI warns about it).
 */
class Fx(val main: String, private val rates: Map<String, Rate>) {

    fun hasRate(currency: String): Boolean = currency == main || rates.containsKey(currency)

    fun toMain(cents: Long, currency: String): Long {
        if (currency == main) return cents
        val r = rates[currency]?.perMain ?: return cents
        if (r <= 0.0) return cents
        return (cents / r).roundToLong()
    }

    /** Units of [currency] for 1 unit of the main currency, or null if unknown. */
    fun perMain(currency: String): Double? = if (currency == main) 1.0 else rates[currency]?.perMain

    /** Main-currency cents into [currency] (unknown rate: unchanged). */
    fun fromMain(cents: Long, currency: String): Long {
        if (currency == main) return cents
        val r = rates[currency]?.perMain ?: return cents
        return (cents * r).roundToLong()
    }
}

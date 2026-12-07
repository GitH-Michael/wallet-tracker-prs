package app.wallettracker.domain

import app.wallettracker.data.Rate
import kotlin.math.roundToLong

/**
 * Converts amounts to the main currency using the rates the user entered.
 * A currency without a rate (none yet, or one of 0 or less) has no converted value: it is left out of every
 * sum, total, slice and "≈" line until its rate arrives, not counted 1:1 (Home says which currencies are missing).
 * Idea and first version by GitH-Michael (PR 3).
 */
class Fx(val main: String, private val rates: Map<String, Rate>) {

    /** The one "has a rate" rule: the main currency, or a currency with a rate above 0. */
    fun hasRate(currency: String): Boolean = currency == main || (rates[currency]?.perMain ?: 0.0).let { it > 0.0 && it.isFinite() }

    /** [cents] of [currency] in the main currency, or null when [currency] has no rate. For "≈" lines. */
    fun toMainOrNull(cents: Long, currency: String): Long? {
        if (currency == main) return cents
        if (!hasRate(currency)) return null
        return (cents / rates.getValue(currency).perMain).roundToLong()
    }

    /** Same, for sums: an amount in a currency with no rate counts 0 (left out). */
    fun toMain(cents: Long, currency: String): Long = toMainOrNull(cents, currency) ?: 0L

    /** Units of [currency] for 1 unit of the main currency, or null if unknown. */
    fun perMain(currency: String): Double? = if (currency == main) 1.0 else rates[currency]?.perMain

    /** Main-currency cents into [currency], or null when [currency] has no rate. */
    fun fromMainOrNull(cents: Long, currency: String): Long? {
        if (currency == main) return cents
        if (!hasRate(currency)) return null
        return (cents * rates.getValue(currency).perMain).roundToLong()
    }

    /** Same, for sums: no rate counts 0 (left out). */
    fun fromMain(cents: Long, currency: String): Long = fromMainOrNull(cents, currency) ?: 0L

    /** [cents] of [from] in [to] through the main currency, or null when either has no rate. */
    fun convertOrNull(cents: Long, from: String, to: String): Long? =
        if (from == to) cents else toMainOrNull(cents, from)?.let { fromMainOrNull(it, to) }
}

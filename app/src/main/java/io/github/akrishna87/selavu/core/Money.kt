package io.github.akrishna87.selavu.core

import kotlin.math.abs

object Money {
    /**
     * Reads what was typed into an amount box ("250", "1,200.5", "₹ 99.99") as paise/cents.
     * Returns null for anything that isn't a positive amount with at most two decimals.
     */
    fun parse(text: String): Long? {
        // "1.5E+05", as spreadsheets shorten long numbers, isn't 1.505; and the dot of "Rs." isn't a decimal point.
        if (EXPONENT in text) return null
        val cleaned = text.replace(ABBREVIATION, "").filter { it.isDigit() || it == '.' }
        if (cleaned.isEmpty() || cleaned.count { it == '.' } > 1) return null
        val whole = cleaned.substringBefore('.')
        val fraction = cleaned.substringAfter('.', "")
        if (fraction.length > 2 || whole.length > 13) return null
        val units = (whole.ifEmpty { "0" }).toLong() * 100 + fraction.padEnd(2, '0').ifEmpty { "0" }.toLong()
        return units.takeIf { it > 0 }
    }

    private val EXPONENT = Regex("\\d[eE][+-]?\\d")
    private val ABBREVIATION = Regex("\\p{L}\\.")

    /** The amount as it would be typed back into the amount box, e.g. "250" or "99.5". */
    fun plain(amount: Long): String {
        val whole = amount / 100
        val fraction = amount % 100
        return when {
            fraction == 0L -> "$whole"
            fraction % 10 == 0L -> "$whole.${fraction / 10}"
            else -> "$whole.${fraction.toString().padStart(2, '0')}"
        }
    }

    /**
     * "₹1,25,000" (Indian grouping for rupees), "$125,000.50" for other currencies.
     * Paise are shown only when there are some.
     */
    fun format(amount: Long, currency: String, sign: Boolean = false): String {
        val a = abs(amount)
        val whole = group((a / 100).toString(), indian = currency == "₹")
        val fraction = a % 100
        val number = if (fraction == 0L) whole else "$whole.${fraction.toString().padStart(2, '0')}"
        val prefix = when {
            amount < 0 -> "−"
            sign && amount > 0 -> "+"
            else -> ""
        }
        return "$prefix$currency$number"
    }

    private fun group(digits: String, indian: Boolean): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val size = if (indian) 2 else 3
        val groups = rest.reversed().chunked(size).map { it.reversed() }.reversed()
        return groups.joinToString(",") + "," + last3
    }
}

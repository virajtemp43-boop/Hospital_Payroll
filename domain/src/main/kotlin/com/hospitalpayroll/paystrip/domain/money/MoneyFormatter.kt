package com.hospitalpayroll.paystrip.domain.money

import com.hospitalpayroll.paystrip.domain.model.RoundingModeSetting
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Deterministic Indian Rupee formatter and exact-decimal helper.
 * Uses BigDecimal exclusively; never binary floating-point.
 */
object MoneyFormatter {

    val ZERO: BigDecimal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)

    fun ofRupees(value: Long): BigDecimal =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)

    fun ofString(raw: String): BigDecimal? {
        val ascii = raw.map { ch ->
            if (ch in '\u0AE6'..'\u0AEF') Char('0'.code + (ch.code - '\u0AE6'.code)) else ch
        }.joinToString("")
        val cleaned = ascii.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        return runCatching { BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP) }.getOrNull()
    }

    fun applyRounding(amount: BigDecimal, mode: RoundingModeSetting): BigDecimal =
        when (mode) {
            RoundingModeSetting.NEAREST_RUPEE -> amount.setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.UNNECESSARY)
            RoundingModeSetting.EXACT_PAISE -> amount.setScale(2, RoundingMode.HALF_UP)
        }

    fun formatInr(
        amount: BigDecimal,
        includePaise: Boolean = false,
        showSignForNegative: Boolean = true
    ): String {
        val negative = amount < BigDecimal.ZERO
        val absVal = amount.abs()
        val rounded = if (includePaise) {
            absVal.setScale(2, RoundingMode.HALF_UP)
        } else {
            absVal.setScale(0, RoundingMode.HALF_UP)
        }
        val plain = rounded.toPlainString()
        val parts = plain.split(".")
        val intPart = parts[0]
        val grouped = groupIndianDigits(intPart)
        val body = if (includePaise && parts.size > 1) "$grouped.${parts[1]}" else grouped
        return if (negative && showSignForNegative) "-₹$body" else "₹$body"
    }

    fun groupIndianDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val sb = StringBuilder()
        var idx = rest.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            if (sb.isNotEmpty()) sb.insert(0, ',')
            sb.insert(0, rest.substring(start, idx))
            idx = start
        }
        return "$sb,$lastThree"
    }
}

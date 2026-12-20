package com.hospitalpayroll.paystrip.ui.theme

import androidx.compose.runtime.Composable
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import java.math.BigDecimal

/**
 * Converts ASCII digits ('0'..'9') to Gujarati digits ('૦'..'૯') for Gujarati UI display
 * while preserving technical staff codes, run/audit/payslip IDs, emails, and monospace keys.
 */
object LocalizationDigits {

    private val protectedTokenRegex = Regex(
        """(?i)(?:CC-HSP|HSP|PS|RUN|USR|AUD|NTC|BATCH|PAY|RULE|EXP|INP|DEPT|IMP|ARR|QRY|REC)-[A-Z0-9-]+|[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}"""
    )

    fun toGujaratiDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                if (ch in '0'..'9') Char('\u0AE6'.code + (ch.code - '0'.code)) else ch
            )
        }
        return sb.toString()
    }

    fun toAsciiDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                if (ch in '\u0AE6'..'\u0AEF') Char('0'.code + (ch.code - '\u0AE6'.code)) else ch
            )
        }
        return sb.toString()
    }

    fun localizeDisplayNumbers(text: String, languageCode: String): String {
        if (languageCode != "gu" || text.isEmpty()) return text
        if (text.none { it in '0'..'9' }) return text
        val matches = protectedTokenRegex.findAll(text).toList()
        if (matches.isEmpty()) return toGujaratiDigits(text)

        val out = StringBuilder(text.length)
        var cursor = 0
        for (m in matches) {
            if (m.range.first > cursor) {
                out.append(toGujaratiDigits(text.substring(cursor, m.range.first)))
            }
            out.append(m.value)
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            out.append(toGujaratiDigits(text.substring(cursor)))
        }
        return out.toString()
    }

    fun formatInr(amount: BigDecimal, languageCode: String, includePaise: Boolean = false): String =
        localizeDisplayNumbers(MoneyFormatter.formatInr(amount, includePaise), languageCode)
}

@Composable
fun String.locDigits(): String = LocalizationDigits.localizeDisplayNumbers(this, LocalLanguageCode.current)

@Composable
fun Int.locDigits(): String = LocalizationDigits.localizeDisplayNumbers(this.toString(), LocalLanguageCode.current)

@Composable
fun BigDecimal.formatInrLoc(includePaise: Boolean = false): String =
    LocalizationDigits.formatInr(this, LocalLanguageCode.current, includePaise)

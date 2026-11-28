package com.example.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val label: String
)

object CurrencyFormatter {
    val supportedCurrencies = listOf(
        CurrencyOption("USD", "$", "US Dollar ($)"),
        CurrencyOption("INR", "₹", "Indian Rupee (₹)"),
        CurrencyOption("EUR", "€", "Euro (€)"),
        CurrencyOption("GBP", "£", "British Pound (£)"),
        CurrencyOption("CAD", "CA$", "Canadian Dollar (CA$)"),
        CurrencyOption("AUD", "A$", "Australian Dollar (A$)"),
        CurrencyOption("JPY", "¥", "Japanese Yen (¥)")
    )

    fun symbolFor(code: String): String =
        supportedCurrencies.firstOrNull { it.code.equals(code, ignoreCase = true) }?.symbol ?: "$"

    fun format(cents: Long, currencyCode: String = "USD", compactZeroCents: Boolean = false): String {
        val symbol = symbolFor(currencyCode)
        val sign = if (cents < 0) "-" else ""
        val absCents = abs(cents)
        val major = absCents / 100.0
        val nf = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            if (compactZeroCents && absCents % 100L == 0L) {
                minimumFractionDigits = 0
                maximumFractionDigits = 0
            } else {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
        }
        return "$sign$symbol${nf.format(major)}"
    }

    fun formatCompact(cents: Long, currencyCode: String = "USD"): String {
        val symbol = symbolFor(currencyCode)
        val absCents = abs(cents)
        val major = absCents / 100.0
        val sign = if (cents < 0) "-" else ""
        return when {
            major >= 1_000_000 -> String.format(Locale.US, "%s%s%.1fM", sign, symbol, major / 1_000_000.0)
            major >= 10_000 -> String.format(Locale.US, "%s%s%.1fk", sign, symbol, major / 1_000.0)
            major >= 1_000 -> String.format(Locale.US, "%s%s%.1fk", sign, symbol, major / 1_000.0)
            absCents % 100L == 0L -> String.format(Locale.US, "%s%s%.0f", sign, symbol, major)
            else -> String.format(Locale.US, "%s%s%.2f", sign, symbol, major)
        }
    }

    fun parseToCents(input: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value < 0.0 || value > 1_000_000_000.0) return null
        return (value * 100.0).roundToLong()
    }

    fun centsToEditableText(cents: Long): String {
        if (cents <= 0L) return ""
        return if (cents % 100L == 0L) {
            (cents / 100L).toString()
        } else {
            String.format(Locale.US, "%.2f", cents / 100.0)
        }
    }
}

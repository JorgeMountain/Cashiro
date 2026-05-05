package com.ritesh.cashiro.utils

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Utility functions for currency formatting
 */
object CurrencyUtils {
    
    private val colombianLocale = Locale.Builder().setLanguage("es").setRegion("CO").build()
    private val colombianCurrencyFormat = NumberFormat.getCurrencyInstance(colombianLocale).apply {
        currency = Currency.getInstance("COP")
        maximumFractionDigits = 0 // No decimal places for whole amounts
    }
    
    /**
     * Formats a BigDecimal amount as Colombian pesos.
     * @param amount The amount to format
     * @return Formatted string like "₹1,234" or "₹1,23,456"
     */
    fun formatCurrency(amount: BigDecimal): String {
        // For amounts with decimals, show them
        return if (amount.stripTrailingZeros().scale() > 0) {
            val formatter = NumberFormat.getCurrencyInstance(colombianLocale).apply {
                currency = Currency.getInstance("COP")
                maximumFractionDigits = 2
                minimumFractionDigits = 1
            }
            formatter.format(amount)
        } else {
            colombianCurrencyFormat.format(amount)
        }
    }
    
    /**
     * Formats a Double amount as Colombian pesos.
     */
    fun formatCurrency(amount: Double): String {
        return formatCurrency(BigDecimal.valueOf(amount))
    }
    
    /**
     * Formats an Int amount as Colombian pesos.
     */
    fun formatCurrency(amount: Int): String {
        return formatCurrency(BigDecimal(amount))
    }
    
    /**
     * Formats an amount with a custom number of decimal places
     */
    fun formatCurrency(amount: BigDecimal, decimalPlaces: Int): String {
        val formatter = NumberFormat.getCurrencyInstance(colombianLocale).apply {
            currency = Currency.getInstance("COP")
            maximumFractionDigits = decimalPlaces
            minimumFractionDigits = decimalPlaces
        }
        return formatter.format(amount)
    }

    /**
     * Sorts a list of currency codes with COP prioritized first, then alphabetically.
     * This is the standard sorting for currency lists throughout the app.
     *
     * @param currencies List of currency codes to sort
     * @return Sorted list with COP first (if present), then alphabetically
     *
     * Example:
     * ```
     * sortCurrencies(listOf("USD", "EUR", "COP", "GBP"))
     * // Returns: ["COP", "EUR", "GBP", "USD"]
     * ```
     */
    fun sortCurrencies(currencies: List<String>): List<String> {
        return currencies.sortedWith { a, b ->
            when {
                a == "COP" -> -1 // COP first
                b == "COP" -> 1
                else -> a.compareTo(b) // Alphabetical for others
            }
        }
    }
}

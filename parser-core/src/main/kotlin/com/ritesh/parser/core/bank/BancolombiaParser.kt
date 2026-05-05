package com.ritesh.parser.core.bank

import com.ritesh.parser.core.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Parser for Bancolombia SMS messages.
 */
class BancolombiaParser : BankParser() {

    private val supportedSenders = setOf("87400", "85540", "85784")

    override fun getBankName() = "Bancolombia"

    override fun canHandle(sender: String): Boolean {
        return sender in supportedSenders
    }

    override fun getCurrency() = "COP"

    override fun parse(smsBody: String, sender: String, timestamp: Long) =
        super.parse(smsBody, sender, extractMessageTimestamp(smsBody) ?: timestamp)

    override fun isTransactionMessage(message: String): Boolean {
        val lowerMessage = message.lowercase()
        val spanishKeywords = listOf(
            "transferiste",
            "compraste",
            "pagaste",
            "retiraste",
            "recibiste",
            "consignacion",
            "consignaci\u00f3n",
            "consignaci\u00c3\u00b3n"
        )
        return spanishKeywords.any { lowerMessage.contains(it) }
    }

    override fun extractAmount(message: String): BigDecimal? {
        val patterns = listOf(
            Regex("""(?:Transferiste|Compraste|Pagaste)\s+\$?\s*([0-9.,]+)""", RegexOption.IGNORE_CASE),
            Regex("""Retiraste\s+\$?\s*([0-9.,]+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+una\s+transferencia\s+de\s+.+?\s+por\s+\$?\s*([0-9.,]+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+(?:una\s+(?:transferencia|consignaci(?:on|\u00f3n|\u00c3\u00b3n))\s+)?(?:por\s+)?\$?\s*([0-9.,]+)""", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            pattern.find(message)?.let { match ->
                val amount = match.groupValues.getOrNull(1) ?: return null
                return parseColombianAmount(amount)
            }
        }

        return null
    }

    override fun extractTransactionType(message: String): TransactionType? {
        val lower = message.lowercase()
        return when {
            lower.contains("transferiste") -> TransactionType.EXPENSE
            lower.contains("compraste") -> TransactionType.EXPENSE
            lower.contains("pagaste") -> TransactionType.EXPENSE
            lower.contains("retiraste") -> TransactionType.EXPENSE
            lower.contains("recibiste") -> TransactionType.INCOME
            else -> null
        }
    }

    override fun extractMerchant(message: String, sender: String): String? {
        val merchantPatterns = listOf(
            Regex("""Compraste\s+\$?\s*[0-9.,]+\s+en\s+(.+?)\s+con\s+tu""", RegexOption.IGNORE_CASE),
            Regex("""Pagaste\s+\$?\s*[0-9.,]+\s+(?:en|a)\s+(.+?)(?:\s+con\s+tu|\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Retiraste\s+\$?\s*[0-9.,]+\s+en\s+(?:nuestro\s+)?(?:corresponsal\s+)?(.+?)(?:\s+en\s+.+?,|\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Transferiste\s+\$?\s*[0-9.,]+\s+(?:a|para)\s+(.+?)(?:\s+desde|\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+una\s+consignaci(?:on|\u00f3n|\u00c3\u00b3n)\s+por\s+\$?\s*[0-9.,]+\s+desde\s+el\s+corresponsal\s+(.+?)\s+en\s+.+?(?:,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+una\s+consignaci(?:on|\u00f3n|\u00c3\u00b3n)\s+por\s+\$?\s*[0-9.,]+\s+desde\s+(.+?)(?:\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+una\s+transferencia\s+de\s+(.+?)\s+por\s+\$?\s*[0-9.,]+(?:\s+en\s+tu\s+cuenta|\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+una\s+transferencia\s+por\s+\$?\s*[0-9.,]+\s+de\s+(.+?)\s+en\s+tu\s+cuenta""", RegexOption.IGNORE_CASE),
            Regex("""Recibiste\s+\$?\s*[0-9.,]+\s+de\s+(.+?)(?:\s+en\s+tu\s+cuenta|\s*,|\s+el\s+)""", RegexOption.IGNORE_CASE)
        )

        for (pattern in merchantPatterns) {
            pattern.find(message)?.let { match ->
                return cleanBancolombiaMerchant(match.groupValues[1])
            }
        }

        super.extractMerchant(message, sender)?.let { return it }

        val lower = message.lowercase()
        return when {
            lower.contains("transferiste") -> "Transferencia"
            lower.contains("compraste") -> "Compra"
            lower.contains("pagaste") -> "Pago"
            lower.contains("retiraste") -> "Retiro"
            lower.contains("recibiste") -> "Dinero recibido"
            else -> "Bancolombia"
        }
    }

    override fun extractAccountLast4(message: String): String? {
        val patterns = listOf(
            Regex("""T\.?\s*Deb\s*\*+(\d{4})""", RegexOption.IGNORE_CASE),
            Regex("""T\.?\s*Cred\s*\*+(\d{4})""", RegexOption.IGNORE_CASE),
            Regex("""(?:cuenta|cta)\s*\*+(\d{4})""", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            pattern.find(message)?.let { return it.groupValues[1] }
        }

        return super.extractAccountLast4(message)
    }

    override fun detectIsCard(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("t.deb") ||
            lower.contains("t. deb") ||
            lower.contains("t cred") ||
            lower.contains("t.cred") ||
            super.detectIsCard(message)
    }

    private fun parseColombianAmount(rawAmount: String): BigDecimal? {
        val clean = rawAmount.trim().replace(" ", "")
        val lastComma = clean.lastIndexOf(',')
        val lastDot = clean.lastIndexOf('.')

        val normalized = when {
            lastComma >= 0 && lastDot >= 0 -> {
                if (lastComma > lastDot) {
                    clean.replace(".", "").replace(",", ".")
                } else {
                    clean.replace(",", "")
                }
            }
            lastComma >= 0 -> {
                val digitsAfter = clean.length - lastComma - 1
                if (digitsAfter == 3) clean.replace(",", "") else clean.replace(",", ".")
            }
            lastDot >= 0 -> {
                val digitsAfter = clean.length - lastDot - 1
                if (digitsAfter == 3) clean.replace(".", "") else clean
            }
            else -> clean
        }

        return normalized.toBigDecimalOrNull()
    }

    private fun extractMessageTimestamp(message: String): Long? {
        val pattern = Regex(
            """el\s+(\d{2})/(\d{2})/(\d{2,4})(?:\s+a\s+las)?\s+(\d{2}):(\d{2})""",
            RegexOption.IGNORE_CASE
        )
        val match = pattern.find(message) ?: return null
        return try {
            val year = match.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            val dateTime = LocalDateTime.of(
                LocalDate.of(year, match.groupValues[2].toInt(), match.groupValues[1].toInt()),
                LocalTime.of(match.groupValues[4].toInt(), match.groupValues[5].toInt())
            )
            dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    private fun cleanBancolombiaMerchant(raw: String): String {
        return raw
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim(',', '.', ':', ';')
    }
}

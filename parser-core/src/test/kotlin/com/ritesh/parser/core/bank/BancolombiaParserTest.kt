package com.ritesh.parser.core.bank

import com.ritesh.parser.core.TransactionType
import com.ritesh.parser.core.test.ExpectedTransaction
import com.ritesh.parser.core.test.ParserTestCase
import com.ritesh.parser.core.test.ParserTestUtils
import com.ritesh.parser.core.test.SimpleTestCase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class BancolombiaParserTest {

    private val parser = BancolombiaParser()

    @TestFactory
    fun `bancolombia parser handles key paths`(): List<DynamicTest> {
        ParserTestUtils.printTestHeader(
            parserName = "Bancolombia",
            bankName = parser.getBankName(),
            currency = parser.getCurrency()
        )

        val cases = listOf(
            ParserTestCase(
                name = "Debit purchase with card",
                message = "Bancolombia: Compraste $16.036,00 en DiDi CO Food con tu T.Deb *4470, el 01/05/2026 a las 11:53.",
                sender = "85784",
                expected = ExpectedTransaction(
                    amount = BigDecimal("16036.00"),
                    currency = "COP",
                    type = TransactionType.EXPENSE,
                    merchant = "DiDi CO Food",
                    accountLast4 = "4470",
                    isFromCard = true
                )
            ),
            ParserTestCase(
                name = "Received transfer",
                message = "Bancolombia: Recibiste una transferencia por $870,000 de SAMPLE SENDER en tu cuenta **5726, el 30/04/2026 a las 13:19.",
                sender = "85784",
                expected = ExpectedTransaction(
                    amount = BigDecimal("870000"),
                    currency = "COP",
                    type = TransactionType.INCOME,
                    merchant = "SAMPLE SENDER",
                    accountLast4 = "5726",
                    isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Received transfer with sender before amount",
                message = "Bancolombia: SAMPLE CUSTOMER, recibiste una transferencia de SAMPLE PAYER por $150,000.00 en tu cuenta *5726 conectada a la llave registrada.",
                sender = "85540",
                expected = ExpectedTransaction(
                    amount = BigDecimal("150000.00"),
                    currency = "COP",
                    type = TransactionType.INCOME,
                    merchant = "SAMPLE PAYER",
                    accountLast4 = "5726",
                    isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Received cash deposit from correspondent",
                message = "Bancolombia: Recibiste una consignacion por $100,000 desde el corresponsal MULTIPAGAS PITALITO en PITALITO, el 27/04/26 14:11.",
                sender = "85540",
                expected = ExpectedTransaction(
                    amount = BigDecimal("100000"),
                    currency = "COP",
                    type = TransactionType.INCOME,
                    merchant = "MULTIPAGAS PITALITO",
                    isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Cash withdrawal from correspondent",
                message = "Bancolombia: Retiraste $60,000 en nuestro corresponsal SAMPLE LOCATION en SAMPLE CITY, el 04/05/26 a las 17:08.",
                sender = "85784",
                expected = ExpectedTransaction(
                    amount = BigDecimal("60000"),
                    currency = "COP",
                    type = TransactionType.EXPENSE,
                    merchant = "SAMPLE LOCATION",
                    isFromCard = false
                )
            ),
            ParserTestCase(
                name = "Non transaction message",
                message = "Bancolombia: Tu saldo esta disponible para consulta.",
                sender = "85540",
                shouldParse = false
            )
        )

        val handleCases = listOf(
            "87400" to true,
            "85540" to true,
            "85784" to true,
            "12345" to false,
            "BANCOL" to false
        )

        return ParserTestUtils.runTestSuite(parser, cases, handleCases, "Bancolombia Parser Tests")
    }

    @TestFactory
    fun `factory resolves bancolombia`(): List<DynamicTest> {
        val cases = listOf(
            SimpleTestCase(
                bankName = "Bancolombia",
                sender = "85540",
                currency = "COP",
                message = "Bancolombia: Recibiste una consignacion por $100,000 desde el corresponsal MULTIPAGAS PITALITO en PITALITO, el 27/04/26 14:11.",
                expected = ExpectedTransaction(
                    amount = BigDecimal("100000"),
                    currency = "COP",
                    type = TransactionType.INCOME,
                    merchant = "MULTIPAGAS PITALITO"
                ),
                shouldHandle = true
            )
        )

        return ParserTestUtils.runFactoryTestSuite(cases, "Bancolombia Factory Tests")
    }

    @Test
    fun `bancolombia parser uses message timestamp with two digit year`() {
        val message = "Bancolombia: Recibiste una consignacion por $100,000 desde el corresponsal MULTIPAGAS PITALITO en PITALITO, el 27/04/26 14:11."

        val parsed = parser.parse(message, "85540", 0L)
        val parsedDateTime = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(parsed!!.timestamp),
            ZoneId.systemDefault()
        )

        assertEquals(LocalDateTime.of(2026, 4, 27, 14, 11), parsedDateTime)
    }
}

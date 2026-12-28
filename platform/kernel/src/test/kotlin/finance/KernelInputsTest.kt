package finance

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Caps
import finance.shared.kernel.DomainError
import finance.shared.kernel.Email
import finance.shared.kernel.Login
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.shared.kernel.Search
import finance.shared.kernel.Text
import finance.shared.kernel.isMoneyText
import finance.shared.kernel.moneyText
import finance.shared.kernel.pageCursor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

/** O que uma pessoa digita é conferido pelos tipos do núcleo, com mensagem fixa. */
@Tag("unit")
class KernelInputsTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun businessDatesStayBetween2000AndToday() {
        assertEquals(today, BusinessDate.of(today, today))
        assertEquals(BusinessDate.FIRST, BusinessDate.of(BusinessDate.FIRST, today))
        for (date in listOf(LocalDate.of(1900, 1, 1), LocalDate.of(1999, 12, 31), today.plusDays(1), LocalDate.of(9999, 12, 31))) {
            assertEquals(
                "Informe uma data entre 01/01/2000 e hoje",
                assertThrows<DomainError.Invalid> {
                    BusinessDate.of(date, today)
                }.message,
            )
        }
        BusinessDate.period(LocalDate.of(2025, 3, 10), LocalDate.of(2026, 3, 10))
        assertEquals(
            "O período máximo é de 1 ano",
            assertThrows<DomainError.Invalid> { BusinessDate.period(LocalDate.of(2025, 3, 10), LocalDate.of(2026, 3, 11)) }.message,
        )
        assertThrows<DomainError.Invalid> { BusinessDate.period(BusinessDate.FIRST, BusinessDate.LAST_QUERY) }
        assertThrows<DomainError.Invalid> { BusinessDate.period(LocalDate.MIN, today) }
        assertThrows<DomainError.Invalid> { BusinessDate.period(today, LocalDate.MAX) }
    }

    /** Sem uma das datas, não há o que conferir. */
    @Test fun aPeriodStartsNoLaterThanItEnds() {
        BusinessDate.ordered(today, today)
        BusinessDate.ordered(today.minusDays(1), today)
        BusinessDate.ordered(null, today)
        BusinessDate.ordered(today, null)
        BusinessDate.ordered(null, null)
        val reversed = assertThrows<DomainError.Invalid> { BusinessDate.ordered(today, today.minusDays(1)) }
        assertEquals("A data inicial não pode ser posterior à data final", reversed.message)
    }

    @Test fun queryPeriodsMayTouchBothEndsOfTheSupportedRange() {
        BusinessDate.period(BusinessDate.FIRST, BusinessDate.FIRST)
        BusinessDate.period(BusinessDate.LAST_QUERY, BusinessDate.LAST_QUERY)
        for ((from, until) in listOf(
            BusinessDate.FIRST.minusDays(1) to BusinessDate.FIRST,
            BusinessDate.FIRST to BusinessDate.FIRST.minusDays(1),
            BusinessDate.LAST_QUERY.plusDays(1) to BusinessDate.LAST_QUERY,
            BusinessDate.LAST_QUERY to BusinessDate.LAST_QUERY.plusDays(1),
        )) {
            assertEquals(
                "Informe um período entre 2000 e 2100",
                assertThrows<DomainError.Invalid> { BusinessDate.period(from, until) }.message,
                "$from..$until",
            )
        }
    }

    /** A lista de uma mensagem leva vírgulas e "e" só antes do último. */
    @Test fun aListInAMessageReadsLikeASentence() {
        assertEquals("a", Text.series(listOf("a")))
        assertEquals("a e b", Text.series(listOf("a", "b")))
        assertEquals("a, b e c", Text.series(listOf("a", "b", "c")))
    }

    /** Toda recusa que vai à tela termina com ponto final, uma vez só. */
    @Test fun aRefusalEndsWithAFullStop() {
        assertEquals("Login em uso.", Text.sentence("Login em uso"))
        assertEquals("O cadastro foi alterado. Atualize a página.", Text.sentence("O cadastro foi alterado. Atualize a página."))
        assertEquals("Saldo menor que o valor (R$ 10,00).", Text.sentence("Saldo menor que o valor (R$ 10,00)"))
        assertEquals("Confirma?", Text.sentence("Confirma?"))
        assertEquals("Pronto!", Text.sentence("Pronto!"))
    }

    @Test fun textDropsControlAndInvisibleCharactersAndLimitsLength() {
        assertEquals("CAT", Text.clean(" C\u0000A\u200BT "))
        assertEquals("Conta 2", Text.clean("Conta\u00A02"))
        // O ordinal fica como digitado, e o resto continua em NFKC; a chave segue igual à de "2a".
        assertEquals("2ª via do 1º boleto", Text.clean(" 2ª via do 1º boleto "))
        assertEquals("ABª", Text.clean("ＡＢª"))
        assertEquals(Text.key("2a prestacao"), Text.key("2ª prestação"))
        assertEquals("ABC", Text.of("ＡＢＣ", 3) { "x" })
        // O campo opcional só com espaço ou com o que ninguém vê é um campo sem valor.
        assertEquals(listOf(null, null, "ABC"), listOf(null, " \u200B", " ＡＢＣ ").map(Text::optional))
        assertEquals(Text.key("CAT"), Text.key("cát"))
        assertEquals(Text.key("CAT"), Text.key("C\u200BAT"))
        val tooLong = "a".repeat(10_000)
        assertEquals("Nome longo", assertThrows<DomainError.Invalid> { Text.of(tooLong, 160) { "Nome longo" } }.message)
        assertThrows<DomainError.Invalid> { Text.of("\u200B ", 160) { "Vazio" } }
        assertEquals("a", Text.of(" a ", 1) { "x" })
        assertEquals("cafe conta", Text.key(" Caf\u00E9 CONTA\u200B "))
    }

    @Test fun aDescriptionHasUpTo160Characters() {
        assertEquals("d".repeat(160), Text.description(" " + "d".repeat(160)))
        for (bad in listOf("", " ", "d".repeat(161))) {
            val refused = assertThrows<DomainError.Invalid> { Text.description(bad) }
            assertEquals("Informe uma descrição de até 160 caracteres", refused.message)
        }
    }

    @Test fun aNameHasUpTo160Characters() {
        assertEquals("n".repeat(160), Text.name(" " + "n".repeat(160)))
        for (bad in listOf("", " \u200B", "n".repeat(161))) {
            assertEquals("Informe um nome de até 160 caracteres", assertThrows<DomainError.Invalid> { Text.name(bad) }.message)
        }
    }

    @Test fun loginsAreLowercaseAsciiOnly() {
        for (ok in listOf("ana", "ana.silva", "op_01", "a-b", "x".repeat(Login.MIN), "x".repeat(Login.MAX))) assertTrue(Login.valid(ok), ok)
        for (bad in listOf(
            "x".repeat(Login.MIN - 1),
            "Ana",
            "a\u200Bdmin",
            "joão",
            "ana silva",
            "x".repeat(Login.MAX + 1),
            "",
        )) {
            assertFalse(Login.valid(bad), bad)
        }
    }

    @Test fun anEmailLooksLikeAnAddress() {
        assertEquals("ana@empresa.example", Email.of(" ana@\u200Bempresa.example "))
        assertEquals("a@b.co", Email.of("a@b.co"))
        Email.of("a".repeat(242) + "@empresa.com")
        for (bad in listOf("", "ana", "ana@", "@empresa.example", "ana@empresa", "ana a@b.co", "a".repeat(243) + "@empresa.com")) {
            assertEquals("E-mail inválido", assertThrows<DomainError.Invalid> { Email.of(bad) }.message, bad)
        }
    }

    @Test fun moneyHasTwoPlacesAndACeiling() {
        assertEquals("0.00", moneyText("0", Caps.DOCUMENT) { "x" }.toString())
        assertEquals("100000000000.00", moneyText("100000000000", Caps.DOCUMENT) { "x" }.toString())
        for (bad in listOf("-1", "1.234", "1e18", "NaN", "abc", "100000000000.01", "9999999999999")) {
            assertEquals("Valor", assertThrows<DomainError.Invalid> { moneyText(bad, Caps.DOCUMENT) { "Valor" } }.message, bad)
        }
    }

    @Test fun aCeilingIsWrittenAsTheScreenWritesAmounts() = assertEquals("R$ 100.000.000.000,00", Caps.amount(Caps.DOCUMENT))

    @Test fun centsAreExactAndMoneyStopsAtTheCeiling() {
        assertEquals("12.34", Money.ofCents(1234).toString())
        assertEquals(1234L, Money.of("12.34".toBigDecimal()).cents)
        assertTrue(isMoneyText("100000000000", Caps.DOCUMENT))
        assertFalse(isMoneyText("100000000000.01", Caps.DOCUMENT))
        assertFalse(isMoneyText("1.234", Caps.DOCUMENT))
    }

    @Test fun pageCarriesTheCursorOfTheLastShownRowOnlyWhenAnotherPageExists() {
        val full = Page.of((1..Page.SIZE + 1).map { it to "x$it" }) { listOf(it.first, it.second) }
        assertEquals(Page.SIZE, full.items.size)
        assertEquals("${Page.SIZE}~x${Page.SIZE}", full.next)
        assertEquals(null, Page.of((1..Page.SIZE).toList()) { listOf(it) }.next)
        assertEquals(listOf(2, 4), Page.of(listOf(1, 2)) { listOf(it) }.map { it.map { n -> n * 2 } }.items)
        assertEquals(7L to "a", pageCursor("7~a", 2) { it[0].toLong() to it[1] })
        assertEquals(null, pageCursor(null, 1) { it })
        for (bad in listOf("7", "x~a")) assertThrows<DomainError.Invalid> { pageCursor(bad, 2) { it[0].toLong() } }
    }

    /** A busca das listas é limpa e limitada; vazia, é a falta de busca. */
    @Test fun searchIsCleanAndBounded() {
        assertNull(Search.of(null))
        assertNull(Search.of(" \u200B "))
        assertEquals("Ana", Search.of(" A\u0000na "))
        assertEquals("x".repeat(Search.MAX), Search.of("x".repeat(Search.MAX)))
        assertEquals("Busque com até 100 caracteres", assertThrows<DomainError.Invalid> { Search.of("x".repeat(Search.MAX + 1)) }.message)
    }
}

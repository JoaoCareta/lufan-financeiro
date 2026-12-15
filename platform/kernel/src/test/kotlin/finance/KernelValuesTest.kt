package finance

import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DecimalText
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.shared.kernel.Reason
import finance.shared.kernel.Shown
import finance.shared.kernel.TYPED_DECIMALS_REFUSAL
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed
import finance.shared.kernel.plain
import finance.shared.kernel.stored
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

private enum class Regime(override val key: String) : Keyed {
    CASH("caixa"),
    ACCRUAL("competencia"),
}

/** Valores do núcleo: igualdade pelo valor, arredondamento e forma no contrato. */
@Tag("unit")
class KernelValuesTest {
    private fun d(text: String) = text.toBigDecimal()

    @Test fun moneyKeepsCentsAndComparesByValue() {
        assertEquals("12.35", Money.of(d("12.345")).toString())
        assertEquals("12.34", Money.of(d("12.344")).toString())
        assertEquals("10.00", Money.of(d("10")).toString())
        assertEquals(Money.of(d("10")), Money.of(d("10.000")))
        assertEquals(Money.of(d("10")).hashCode(), Money.of(d("10.00")).hashCode())
        assertEquals(d("1E+1").hashCode(), Money.of(d("10")).hashCode())
        assertNotEquals(Money.of(d("10")), Money.of(d("10.01")))
        assertFalse(Money.of(d("10")).equals(d("10")))
        assertEquals("-5.00", (Money.of(d("12.50")) - Money.of(d("17.5"))).toString())
        assertEquals("30.00", (Money.of(d("12.50")) + Money.of(d("17.5"))).toString())
        assertEquals("125.00", (Money.of(d("12.50")) * 10).toString())
        assertEquals("0.00", Money.ZERO.toString())
        assertTrue(Money.of(d("1")) < Money.of(d("1.01")))
    }

    @Test fun decimalHelpersAndReason() {
        assertEquals("1.5", d("1.500").plain())
        assertEquals("100", d("1E+2").plain())
        assertTrue(DecimalText.matches("123456789012.12"))
        assertFalse(DecimalText.matches("1234567890123"))
        assertFalse(DecimalText.matches("1,5"))
        assertEquals("Lançado em duplicidade", Reason.of("  Lançado em duplicidade ").text)
        assertEquals(500, Reason.of("r".repeat(500)).text.length)
        assertThrows<DomainError.Invalid> { Reason.of("   ") }
        assertThrows<DomainError.Invalid> { Reason.of("r".repeat(501)) }
        assertEquals("empresa" to "grupo", CompanyId("empresa").toString() to GroupId("grupo").toString())
        assertEquals("empresa" to "grupo", (CompanyId("empresa") as Any).toString() to (GroupId("grupo") as Any).toString())
    }

    /** A recusa das casas a mais tem uma mensagem só, qualquer que seja o campo. */
    @Test fun typedDecimalsTakeAtMostTwoPlaces() {
        assertEquals("Informe no máximo 2 casas decimais", TYPED_DECIMALS_REFUSAL)
        for (ok in listOf("0", "1.5", "1.12", "999999999999.99")) assertEquals(d(ok), DecimalText.parse(ok) { "x" })
        assertEquals(d("1.100"), DecimalText.parse("1.100") { "x" })
        for (bad in listOf("1.125", "0.001")) {
            assertEquals(TYPED_DECIMALS_REFUSAL, assertThrows<DomainError.Invalid> { DecimalText.parse(bad) { "x" } }.message, bad)
        }
        for (bad in listOf("1,5", "-1")) {
            assertEquals("x", assertThrows<DomainError.Invalid> { DecimalText.parse(bad) { "x" } }.message, bad)
        }
    }

    @Test fun reasonRefusalNamesTheLimit() {
        assertEquals("Informe um motivo de até 500 caracteres", assertThrows<DomainError.Invalid> { Reason.of("") }.message)
    }

    @Test fun keyedEntriesAreFoundByTheirStableKey() {
        assertEquals(Regime.ACCRUAL, stored<Regime>("competencia"))
        assertEquals(Regime.CASH, stored<Regime>("caixa"))
        assertEquals(Regime.ACCRUAL, keyed<Regime>("competencia"))
        assertNull(keyed<Regime>("ACCRUAL"))
        assertEquals("Chave desconhecida: misto", assertThrows<IllegalStateException> { stored<Regime>("misto") }.message)
        assertThrows<IllegalStateException> { stored<Regime>(null) }
    }

    @Test fun keyedPageDropsTheSortColumnButKeepsItInTheCursor() {
        val rows = (1..Page.SIZE + 1).map { "item$it" to it * 10 }
        val page = Page.ofKeyed(rows) { item, sort -> listOf(sort, item) }
        assertEquals((1..Page.SIZE).map { "item$it" }, page.items)
        assertEquals("${Page.SIZE * 10}~item${Page.SIZE}", page.next)
        assertEquals(Page(listOf("a"), null), Page.ofKeyed(listOf("a" to 1)) { item, sort -> listOf(sort, item) })
    }

    @Test fun guardsRaiseInvalidOrConflictWithTheGivenMessage() {
        ensure(true) { "nunca" }
        ensureNoConflict(true) { "nunca" }
        assertEquals("ok", ensureNotNull("ok") { "nunca" })
        assertEquals("Inválido", assertThrows<DomainError.Invalid> { ensure(false) { "Inválido" } }.message)
        assertEquals("Ausente", assertThrows<DomainError.Invalid> { ensureNotNull(null as String?) { "Ausente" } }.message)
        assertEquals("Em uso", assertThrows<DomainError.Conflict> { ensureNoConflict(false) { "Em uso" } }.message)
    }

    @Test fun shownValuesCarryWhatTheyWereBuiltWith() {
        val actor = Actor("https://idp/realms/demonstracao", "conta-1")
        assertEquals("https://idp/realms/demonstracao" to "conta-1", actor.issuer to actor.subject)
        assertEquals("Sem vencimento", Shown.Plain("Sem vencimento").text)
        assertEquals("Ana" to true, Shown.Account("Ana", true).let { it.name to it.removed })
        assertEquals(false, Shown.Account("Ana", false).removed)
        assertEquals(listOf("Ver"), Shown.Granted(listOf("Ver")).actions)
    }

    @Test fun reasonDropsInvisibleCharacters() {
        assertThrows<DomainError.Invalid> { Reason.of("\u200B\u200E") }
        assertEquals("Lançado em duplicidade", Reason.of("\u200BLançado em duplicidade\u200E").text)
    }
}

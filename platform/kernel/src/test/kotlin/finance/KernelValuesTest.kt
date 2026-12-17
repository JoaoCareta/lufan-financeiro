package finance

import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import finance.shared.kernel.Shown
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed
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

    @Test fun companyAndGroupReadAsTheirText() {
        assertEquals("empresa" to "grupo", (CompanyId("empresa") as Any).toString() to (GroupId("grupo") as Any).toString())
    }

    @Test fun keyedEntriesAreFoundByTheirStableKey() {
        assertEquals(Regime.ACCRUAL, stored<Regime>("competencia"))
        assertEquals(Regime.CASH, stored<Regime>("caixa"))
        assertEquals(Regime.ACCRUAL, keyed<Regime>("competencia"))
        assertNull(keyed<Regime>("ACCRUAL"))
        assertEquals("Chave desconhecida: misto", assertThrows<IllegalStateException> { stored<Regime>("misto") }.message)
        assertThrows<IllegalStateException> { stored<Regime>(null) }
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
}

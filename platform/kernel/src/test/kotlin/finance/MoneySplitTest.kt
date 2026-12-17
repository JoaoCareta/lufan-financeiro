package finance

import finance.shared.kernel.DomainError
import finance.shared.kernel.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Parcelas: a soma é sempre o valor inteiro, e a diferença dos centavos fica na última. */
@Tag("unit")
class MoneySplitTest {
    private fun split(cents: Long, parts: Int) = Money.ofCents(cents).split(parts).map { it.toString() }

    private fun refusal(cents: Long, parts: Int) =
        assertThrows<DomainError.Invalid>("$cents em $parts") { Money.ofCents(cents).split(parts) }.message

    @Test fun leavesTheDifferenceInTheLastPart() =
        assertEquals(listOf("33.33", "33.33", "33.34"), Money.ofCents(10_000).split(3).map { it.toString() })

    @Test fun anExactDivisionHasEqualParts() {
        assertEquals(listOf("25.00", "25.00", "25.00", "25.00"), split(10_000, 4))
        assertEquals(listOf("100.00"), split(10_000, 1))
        assertEquals(listOf("0.01", "0.01", "0.01"), split(3, 3))
    }

    @Test fun thePartsAlwaysAddUpToTheWhole() {
        for (cents in listOf(1L, 99L, 10_001L, 10_000_000_000_000L)) {
            for (parts in listOf(1, 2, 3, 7, 12, 360).filter { it <= cents }) {
                assertEquals(Money.ofCents(cents), Money.ofCents(cents).split(parts).reduce(Money::plus), "$cents em $parts")
            }
        }
    }

    @Test fun refusesPartsBelowOneCent() {
        val error = assertThrows<DomainError.Invalid> { Money.ofCents(2).split(3) }
        assertEquals("O valor não alcança um centavo por parcela", error.message)
        for (cents in listOf(0L, -10_000L)) assertEquals("O valor não alcança um centavo por parcela", refusal(cents, 1))
    }

    @Test fun refusesLessThanOnePart() {
        for (parts in listOf(0, -1)) assertEquals("Informe ao menos uma parcela", refusal(10_000, parts))
    }
}

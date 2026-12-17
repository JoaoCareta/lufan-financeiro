package finance

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.DomainError
import finance.shared.kernel.DueDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

/** Vencimento: aceita o futuro, dentro da faixa do sistema, e a repetição mensal não perde o fim do mês. */
@Tag("unit")
class DueDateTest {
    private val refusal = "Informe um vencimento entre 2000 e 2100"

    @Test fun acceptsAFutureDate() = assertEquals(LocalDate.of(2030, 5, 10), DueDate.of(LocalDate.of(2030, 5, 10)))

    @Test fun staysInsideTheSupportedRange() {
        for (edge in listOf(BusinessDate.FIRST, BusinessDate.LAST_QUERY)) assertEquals(edge, DueDate.of(edge))
        for (outside in listOf(BusinessDate.FIRST.minusDays(1), BusinessDate.LAST_QUERY.plusDays(1))) {
            assertEquals(refusal, assertThrows<DomainError.Invalid> { DueDate.of(outside) }.message, "$outside")
        }
    }

    @Test fun monthlyKeepsTheEndOfTheMonth() = assertEquals(
        listOf("2027-01-31", "2027-02-28", "2027-03-31"),
        (0..2).map { DueDate.monthly(LocalDate.of(2027, 1, 31), it).toString() },
    )

    @Test fun monthlyReachesTheLeapDayAndTheNextYear() {
        assertEquals(LocalDate.of(2028, 2, 29), DueDate.monthly(LocalDate.of(2027, 10, 31), 4))
        assertEquals(LocalDate.of(2028, 1, 15), DueDate.monthly(LocalDate.of(2027, 12, 15), 1))
    }

    @Test fun monthlyCountsOnlyForward() {
        val backwards = assertThrows<DomainError.Invalid> { DueDate.monthly(LocalDate.of(2027, 1, 31), -1) }
        assertEquals("Uma parcela não vence antes da primeira", backwards.message)
    }

    @Test fun monthlyNeverLeavesTheSupportedRange() {
        assertEquals(BusinessDate.LAST_QUERY, DueDate.monthly(BusinessDate.LAST_QUERY, 0))
        assertEquals(refusal, assertThrows<DomainError.Invalid> { DueDate.monthly(BusinessDate.LAST_QUERY, 1) }.message)
    }
}

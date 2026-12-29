package finance

import finance.reports.domain.ReportPeriod
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.YearMonth

@Tag("unit")
class ReportPeriodTest {
    private val today = LocalDate.of(2026, 12, 15)

    private fun period(from: String?, until: String?) = ReportPeriod.of(from?.let(YearMonth::parse), until?.let(YearMonth::parse), today)

    private fun ends(from: String?, until: String?) = period(from, until).let { "${it.from} ${it.until}" }

    private fun refusal(from: String?, until: String?) = assertThrows<DomainError.Invalid> { period(from, until) }.message

    @Test fun theMissingEndCompletesTheYear() {
        assertEquals("2026-01 2026-12", ends(null, null))
        assertEquals("2025-04 2025-12", ends("2025-04", null))
        assertEquals("2025-01 2025-04", ends(null, "2025-04"))
        assertEquals("2025-11 2026-02", ends("2025-11", "2026-02"))
    }

    @Test fun theMonthsIncludeBothEnds() {
        assertEquals(listOf("2025-11", "2025-12", "2026-01"), period("2025-11", "2026-01").months.map { it.toString() })
        assertEquals(listOf("2025-11"), period("2025-11", "2025-11").months.map { it.toString() })
    }

    @Test fun aPeriodHasUpToTwelveMonthsInOrder() {
        assertEquals(12, period("2025-04", "2026-03").months.size)
        assertEquals("O período máximo é de 12 meses", refusal("2025-04", "2026-04"))
        assertEquals("O período máximo é de 12 meses", refusal("1999-12", "2026-04"))
        assertEquals("A data inicial não pode ser posterior à data final", refusal("2026-02", "2026-01"))
    }

    @Test fun aPeriodStaysWithinTheYearsOfTheSystem() {
        assertEquals("2000-01 2000-12", ends("2000-01", null))
        assertEquals("2100-01 2100-12", ends(null, "2100-12"))
        for ((from, until) in listOf("1999-12" to "2000-01", "2100-12" to "2101-01")) {
            assertEquals("Informe um período entre 2000 e 2100", refusal(from, until))
        }
    }
}

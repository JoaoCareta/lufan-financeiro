package finance

import finance.reports.domain.CashPeriod
import finance.reports.domain.DashboardMonth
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

    private fun days(from: String?, until: String?) = CashPeriod.of(from?.let(LocalDate::parse), until?.let(LocalDate::parse), today)

    private fun dayEnds(from: String?, until: String?) = days(from, until).let { "${it.from} ${it.until}" }

    private fun dayRefusal(from: String, until: String) = assertThrows<DomainError.Invalid> { days(from, until) }.message

    @Test fun theMissingDayCompletesTheMonth() {
        assertEquals("2026-12-01 2026-12-31", dayEnds(null, null))
        assertEquals("2028-02-10 2028-02-29", dayEnds("2028-02-10", null))
        assertEquals("2026-02-01 2026-02-10", dayEnds(null, "2026-02-10"))
        assertEquals("2026-02-10 2026-03-05", dayEnds("2026-02-10", "2026-03-05"))
    }

    /** Doze meses terminam na véspera do mesmo dia no ano seguinte. */
    @Test fun aCashPeriodHasUpToTwelveMonthsInOrder() {
        assertEquals("2026-01-15 2027-01-14", dayEnds("2026-01-15", "2027-01-14"))
        assertEquals("2028-02-29 2029-02-28", dayEnds("2028-02-29", "2029-02-28"))
        assertEquals("O período máximo é de 12 meses", dayRefusal("2026-01-15", "2027-01-15"))
        assertEquals("A data inicial não pode ser posterior à data final", dayRefusal("2026-01-15", "2026-01-14"))
        assertEquals("Informe um período entre 2000 e 2100", dayRefusal("1999-12-31", "2000-01-01"))
    }

    /** O fluxo parte do saldo da véspera, e o que só começa depois de hoje, do saldo de hoje. */
    @Test fun aCashPeriodStartsFromTheLastKnownBalance() {
        val bases = listOf("2026-12-14", "2026-12-15", "2026-12-16", "2027-01-01").map { days(it, null).base.toString() }
        assertEquals(listOf("2026-12-13", "2026-12-14", "2026-12-15", "2026-12-15"), bases)
    }

    private fun month(text: String?) = DashboardMonth.of(text?.let(YearMonth::parse), today)

    /** O painel é do mês corrente quando ninguém diz outro, e os doze meses atravessam o ano. */
    @Test fun aDashboardShowsTheTwelveMonthsUntilItsOwn() {
        assertEquals("2026-12", month(null).month.toString())
        val months = month("2026-03").evolution
        assertEquals(listOf("2025-04", "2025-12", "2026-01", "2026-03"), listOf(0, 8, 9, 11).map { months[it].toString() })
        assertEquals(12, months.size)
    }

    /** O mês passado ainda precisa dos vencidos até a véspera; o corrente e o futuro, do que vence até o fim deles. */
    @Test fun aDashboardReadsWhatIsDueAndWhatIsOverdue() {
        val until = listOf("2026-10", "2026-12", "2027-02").map { month(it).dueUntil.toString() }
        assertEquals(listOf("2026-12-14", "2026-12-31", "2027-02-28"), until)
    }

    @Test fun aDashboardStaysWithinTheYearsOfTheSystem() {
        assertEquals(listOf("2000-01", "2100-12"), listOf("2000-01", "2100-12").map { month(it).month.toString() })
        for (outside in listOf("1999-12", "2101-01")) {
            assertEquals("Informe um período entre 2000 e 2100", assertThrows<DomainError.Invalid> { month(outside) }.message)
        }
    }
}

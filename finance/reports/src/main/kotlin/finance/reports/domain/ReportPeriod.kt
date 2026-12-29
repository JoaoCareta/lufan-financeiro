package finance.reports.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.ensure
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private const val LONGEST_PERIOD = 12

/** Os meses de um relatório, com os dois extremos. */
class ReportPeriod private constructor(val from: YearMonth, val until: YearMonth) {
    val months: List<YearMonth> get() = List(monthsBetween(from, until)) { from.plusMonths(it.toLong()) }

    companion object {
        /** A ponta que falta é a do ano da outra: janeiro ou dezembro. Sem nenhuma, o período é o ano de [today]. */
        fun of(from: YearMonth?, until: YearMonth?, today: LocalDate): ReportPeriod {
            val start = from ?: YearMonth.of(until?.year ?: today.year, Month.JANUARY)
            val end = until ?: YearMonth.of(start.year, Month.DECEMBER)
            val (first, last) = start.atDay(1) to end.atEndOfMonth()
            BusinessDate.ordered(first, last)
            ensure(monthsBetween(start, end) <= LONGEST_PERIOD) { "O período máximo é de $LONGEST_PERIOD meses" }
            BusinessDate.period(first, last)
            return ReportPeriod(start, end)
        }

        private fun monthsBetween(from: YearMonth, until: YearMonth) = from.until(until, ChronoUnit.MONTHS).toInt() + 1
    }
}

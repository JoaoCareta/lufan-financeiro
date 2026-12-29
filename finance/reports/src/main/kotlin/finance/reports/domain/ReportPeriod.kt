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
    val months: List<YearMonth> get() = generateSequence(from) { it.plusMonths(1) }.takeWhile { it <= until }.toList()

    companion object {
        /** A ponta que falta é a do ano da outra: janeiro ou dezembro. Sem nenhuma, o período é o ano de [today]. */
        fun of(from: YearMonth?, until: YearMonth?, today: LocalDate): ReportPeriod {
            val start = from ?: YearMonth.of(until?.year ?: today.year, Month.JANUARY)
            val end = until ?: YearMonth.of(start.year, Month.DECEMBER)
            checkPeriod(start.atDay(1), end.atEndOfMonth())
            return ReportPeriod(start, end)
        }
    }
}

/** Os dias de um fluxo de caixa, com os dois extremos, vistos de [today], o dia corrente da empresa. */
class CashPeriod private constructor(val from: LocalDate, val until: LocalDate, val today: LocalDate) {
    /** O dia do saldo de que o fluxo parte: a véspera do período ou, se ele só começa depois de hoje, hoje. */
    val base: LocalDate get() = minOf(from.minusDays(1), today)

    companion object {
        /** A ponta que falta é a do mês da outra: o primeiro dia ou o último. Sem nenhuma, o período é o mês de [today]. */
        fun of(from: LocalDate?, until: LocalDate?, today: LocalDate): CashPeriod {
            val start = from ?: (until ?: today).withDayOfMonth(1)
            val end = until ?: YearMonth.from(start).atEndOfMonth()
            checkPeriod(start, end)
            return CashPeriod(start, end, today)
        }
    }
}

/** O mês de um painel, visto de [today], o dia corrente da empresa. Pode ser um mês que ainda não chegou. */
class DashboardMonth private constructor(val month: YearMonth, val today: LocalDate) {
    /** Os doze meses que terminam no pedido. */
    val evolution: List<YearMonth> get() = List(LONGEST_PERIOD) { month.minusMonths(LONGEST_PERIOD - 1L - it) }

    /** O último vencimento que o painel conta: o do mês ou, no mês que já passou, o da véspera de hoje, pelos vencidos. */
    val dueUntil: LocalDate get() = maxOf(month.atEndOfMonth(), today.minusDays(1))

    companion object {
        /** Sem [month], é o mês de [today]. */
        fun of(month: YearMonth?, today: LocalDate): DashboardMonth {
            val asked = month ?: YearMonth.from(today)
            checkPeriod(asked.atDay(1), asked.atEndOfMonth())
            return DashboardMonth(asked, today)
        }
    }
}

/** Doze meses vão até a véspera do mesmo dia no ano seguinte: de 15/01 a 14/01. */
private fun checkPeriod(from: LocalDate, until: LocalDate) {
    BusinessDate.ordered(from, until)
    ensure(from.until(until, ChronoUnit.MONTHS) < LONGEST_PERIOD) { "O período máximo é de $LONGEST_PERIOD meses" }
    BusinessDate.period(from, until)
}

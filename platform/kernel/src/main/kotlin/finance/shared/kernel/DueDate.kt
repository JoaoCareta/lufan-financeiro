package finance.shared.kernel

import java.time.LocalDate

/** Data de vencimento. Ao contrário da [BusinessDate], aceita o futuro, até [BusinessDate.LAST_QUERY]. */
object DueDate {
    fun of(date: LocalDate): LocalDate {
        ensure(date in BusinessDate.FIRST..BusinessDate.LAST_QUERY) { "Informe um vencimento entre 2000 e 2100" }
        return date
    }

    /**
     * O vencimento [index] meses depois de [first]. A conta parte sempre do primeiro, e não do anterior: 31/01 vence em 28/02
     * e volta a vencer em 31/03.
     */
    fun monthly(first: LocalDate, index: Int): LocalDate {
        ensure(index >= 0) { "Uma parcela não vence antes da primeira" }
        return of(first.plusMonths(index.toLong()))
    }
}

package finance.titles.domain

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.BusinessDate
import finance.shared.kernel.DueDate
import finance.shared.kernel.Search
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed
import java.time.LocalDate

/** O período de vencimento da lista, com as pontas que vierem. */
class DuePeriod private constructor(val from: LocalDate?, val until: LocalDate?) {
    companion object {
        fun of(from: LocalDate?, until: LocalDate?): DuePeriod {
            BusinessDate.ordered(from, until)
            return DuePeriod(from?.let(DueDate::of), until?.let(DueDate::of))
        }
    }
}

/**
 * Quais títulos a lista mostra: os de descrição ou documento parecido com o [text], na situação, no vencimento, do parceiro e da conta do
 * plano pedidos. Com [dueBefore], só os em aberto que venceram antes desse dia.
 */
class TitleFilter private constructor(
    val text: String?,
    val status: TitleStatus?,
    val dueBefore: LocalDate?,
    val due: DuePeriod,
    val party: PartyId?,
    val account: ChartAccountId?,
) {
    companion object {
        /** [overdue] falso é o mesmo que não pedir. [today] é o dia da empresa. */
        fun of(
            search: String?,
            status: String?,
            overdue: Boolean?,
            due: DuePeriod,
            party: PartyId?,
            account: ChartAccountId?,
            today: LocalDate,
        ) = TitleFilter(
            Search.of(search),
            status?.let { ensureNotNull(keyed<TitleStatus>(it)) { "Situação desconhecida" } },
            today.takeIf { overdue == true },
            due,
            party,
            account,
        )
    }
}

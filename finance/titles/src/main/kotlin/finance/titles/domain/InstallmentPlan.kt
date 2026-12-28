package finance.titles.domain

import finance.shared.kernel.DueDate
import finance.shared.kernel.FIRST_REVISION
import finance.shared.kernel.ensure
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import java.util.UUID

/** O lançamento de um valor em parcelas mensais: cada uma é um título, e a diferença dos centavos fica na última. */
object InstallmentPlan {
    private const val MOST = 60

    /** O [total] traz o valor inteiro e o primeiro vencimento; todas as parcelas levam a mesma competência. */
    fun issue(plan: UUID, kind: TitleKind, total: TitleDetails, installments: Int): List<Title> =
        parts(total, installments).mapIndexed { index, details ->
            Title.issue(TitleId(UUID.randomUUID()), kind, Installment(plan, index + 1, installments), details)
        }

    /** O pedido repetido: refeito, dá os mesmos títulos ([issued], na ordem), e nenhum foi editado. Liquidar não conta como editar. */
    fun replays(issued: List<Title>, kind: TitleKind, total: TitleDetails, installments: Int): Boolean =
        issued.map { Triple(it.kind, it.details, it.revision) } == parts(total, installments).map { Triple(kind, it, FIRST_REVISION) }

    private fun parts(total: TitleDetails, installments: Int): List<TitleDetails> {
        ensure(installments in 1..MOST) { "Informe de 1 a $MOST parcelas" }
        return total.amount.split(installments).mapIndexed { index, amount -> total.part(DueDate.monthly(total.dueDate, index), amount) }
    }
}

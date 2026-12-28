package finance.titles.application

import finance.chart.api.ChartAccountSummary
import finance.parties.api.PartySummary
import finance.shared.kernel.Money
import finance.titles.domain.PaymentMethod
import finance.titles.domain.Settlement
import finance.titles.domain.SettlementReversal
import finance.titles.domain.Title
import finance.titles.domain.TitleStatus
import finance.treasury.api.FinancialAccountSummary
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** Uma página da lista, com os totais do filtro inteiro. */
data class TitlePageView(val items: List<TitleView>, val next: String?, val totals: TitleTotals)

/** A ficha: o título, as parcelas do mesmo lançamento, com ele entre elas, e as liquidações dele, também as estornadas. */
data class TitleRecordView(val title: TitleView, val installments: List<InstallmentView>, val settlements: List<SettlementView>)

/**
 * O título como a API o devolve. [overdue] é calculado com o dia da empresa, e [cancellation] é o motivo do cancelado. O parceiro e a
 * conta vão com o nome, também quando já inativos.
 */
data class TitleView(
    val id: UUID,
    val installment: Int,
    val installments: Int,
    val party: TitlePartyView?,
    val account: TitleAccountView,
    val description: String,
    val document: String?,
    val note: String?,
    val competence: YearMonth,
    val dueDate: LocalDate,
    val amount: Money,
    val balance: Money,
    val status: TitleStatus,
    val overdue: Boolean,
    val cancellation: String?,
    val revision: Int,
) {
    companion object {
        fun of(title: Title, party: PartySummary?, account: ChartAccountSummary, today: LocalDate): TitleView {
            val details = title.details
            return TitleView(
                id = title.id.value,
                installment = title.installment,
                installments = title.installments,
                party = party?.let(TitlePartyView::of),
                account = TitleAccountView.of(account),
                description = details.description,
                document = details.document,
                note = details.note,
                competence = details.competence,
                dueDate = details.dueDate,
                amount = details.amount,
                balance = title.balance,
                status = title.status,
                overdue = title.isOverdue(today),
                cancellation = title.cancellation,
                revision = title.revision,
            )
        }
    }
}

/** O parceiro de um título: o resto do cadastro está em Parceiros. */
data class TitlePartyView(val id: UUID, val name: String, val active: Boolean) {
    companion object {
        fun of(party: PartySummary) = TitlePartyView(party.id.value, party.name, party.active)
    }
}

/** A conta do plano de um título. [usable]: ela e o grupo dela estão ativos. */
data class TitleAccountView(val id: UUID, val code: String?, val name: String, val usable: Boolean) {
    companion object {
        fun of(account: ChartAccountSummary) = TitleAccountView(account.id.value, account.code, account.name, account.usable)
    }
}

/** Uma das parcelas do lançamento, para ir de uma à outra. */
data class InstallmentView(
    val id: UUID,
    val installment: Int,
    val dueDate: LocalDate,
    val amount: Money,
    val balance: Money,
    val status: TitleStatus,
    val overdue: Boolean,
) {
    companion object {
        fun of(title: Title, today: LocalDate) = InstallmentView(
            id = title.id.value,
            installment = title.installment,
            dueDate = title.details.dueDate,
            amount = title.details.amount,
            balance = title.balance,
            status = title.status,
            overdue = title.isOverdue(today),
        )
    }
}

/** Uma liquidação do título. [cash] é o que passou pelo caixa, e só o [principal] baixou do saldo. Sem estorno, [reversal] é nulo. */
data class SettlementView(
    val id: UUID,
    val date: LocalDate,
    val principal: Money,
    val interest: Money,
    val fine: Money,
    val discount: Money,
    val cash: Money,
    val account: SettlementAccountView,
    val method: PaymentMethod,
    val reversal: SettlementReversal?,
) {
    companion object {
        fun of(settlement: Settlement, account: FinancialAccountSummary): SettlementView {
            val (date, amounts, _, method) = settlement.draft
            return SettlementView(
                id = settlement.id.value,
                date = date,
                principal = amounts.principal,
                interest = amounts.interest,
                fine = amounts.fine,
                discount = amounts.discount,
                cash = amounts.cash,
                account = SettlementAccountView.of(account),
                method = method,
                reversal = settlement.reversal,
            )
        }
    }
}

/** A conta financeira de uma liquidação, também quando já inativa. */
data class SettlementAccountView(val id: UUID, val name: String, val active: Boolean) {
    companion object {
        fun of(account: FinancialAccountSummary) = SettlementAccountView(account.id.value, account.name, account.active)
    }
}

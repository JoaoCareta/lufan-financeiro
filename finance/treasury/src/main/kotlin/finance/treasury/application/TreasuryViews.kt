package finance.treasury.application

import finance.shared.kernel.Money
import finance.treasury.api.Flow
import finance.treasury.domain.AccountKind
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.StatementEntry
import finance.treasury.domain.Transfer
import java.time.LocalDate
import java.util.UUID

/** As contas da empresa e o que ela tem em todas, também nas inativas. O [total] vai nulo para quem não vê os saldos. */
data class AccountsView(val items: List<FinancialAccountView>, val total: Money?)

/**
 * A conta como a API a devolve. Para quem não tem a permissão deles, o saldo inicial e o atual vão nulos. O inicial vai com sinal:
 * negativo é o da conta que já devia ao banco.
 */
data class FinancialAccountView(
    val id: UUID,
    val name: String,
    val kind: AccountKind,
    val bank: String?,
    val branch: String?,
    val accountNumber: String?,
    val openedOn: LocalDate,
    val opening: Money?,
    val balance: Money?,
    val active: Boolean,
    val revision: Int,
) {
    companion object {
        /** A conta com o [balance], ou sem nenhum valor quando ele é nulo. */
        fun of(account: FinancialAccount, balance: Money?): FinancialAccountView {
            val bank = account.details.bank
            return FinancialAccountView(
                id = account.id.value,
                name = account.details.name.text,
                kind = account.details.kind,
                bank = bank?.bank,
                branch = bank?.branch,
                accountNumber = bank?.number,
                openedOn = account.opening.date,
                opening = balance?.let { account.opening.amount },
                balance = balance,
                active = account.active,
                revision = account.revision,
            )
        }
    }
}

/** A conta de um extrato: o resto do cadastro está na lista das contas. */
data class StatementAccountView(val id: UUID, val name: String, val active: Boolean) {
    companion object {
        fun of(account: FinancialAccount) = StatementAccountView(account.id.value, account.details.name.text, account.active)
    }
}

/**
 * Uma página do extrato. [from] e [until] são o período que valeu. [previous] é o saldo antes da primeira linha da página, e [closing], o
 * do fim do período, igual em todas elas. [next] pede a página seguinte.
 */
data class StatementView(
    val account: StatementAccountView,
    val from: LocalDate,
    val until: LocalDate,
    val previous: Money,
    val items: List<StatementLineView>,
    val next: String?,
    val closing: Money,
)

/**
 * Um lançamento do extrato, com o saldo depois dele. [reversesId] é o lançamento que ele desfaz, e [reversedById], o que o desfez.
 * [transferId] é a transferência de que ele é um lado, a que a tela estorna.
 */
data class StatementLineView(
    val id: UUID,
    val date: LocalDate,
    val flow: Flow,
    val amount: Money,
    val description: String,
    val balance: Money,
    val transferId: UUID?,
    val reversesId: UUID?,
    val reversedById: UUID?,
) {
    companion object {
        fun of(entry: StatementEntry, balance: Money): StatementLineView {
            val movement = entry.movement
            return StatementLineView(
                id = movement.id.value,
                date = movement.date,
                flow = movement.flow,
                amount = movement.amount,
                description = movement.description,
                balance = balance,
                transferId = movement.transfer,
                reversesId = movement.reverses?.value,
                reversedById = entry.reversedBy?.value,
            )
        }
    }
}

/** A transferência. [reversesId] é a que ela estorna, quando é um estorno. */
data class TransferView(
    val id: UUID,
    val fromAccountId: UUID,
    val toAccountId: UUID,
    val date: LocalDate,
    val amount: Money,
    val description: String,
    val reversesId: UUID?,
) {
    companion object {
        fun of(transfer: Transfer): TransferView {
            val draft = transfer.draft
            return TransferView(
                transfer.id,
                draft.from.value,
                draft.to.value,
                draft.date,
                draft.amount,
                draft.description,
                transfer.reverses,
            )
        }
    }
}

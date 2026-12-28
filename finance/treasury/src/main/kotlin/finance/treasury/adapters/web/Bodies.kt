package finance.treasury.adapters.web

import com.fasterxml.jackson.annotation.JsonProperty
import finance.treasury.api.FinancialAccountId
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountEdit
import finance.treasury.domain.AccountKind
import finance.treasury.domain.AccountName
import finance.treasury.domain.BankDetails
import finance.treasury.domain.Opening
import finance.treasury.domain.TransferDraft
import finance.treasury.domain.entryAmount
import java.time.LocalDate
import java.util.UUID

/**
 * Corpo do cadastro de uma conta. O [requestId] nasce na tela, um por conta nova: o reenvio do mesmo pedido leva o mesmo. O [opening]
 * vai sempre positivo, e [overdrawn] diz que a conta já devia.
 */
data class NewFinancialAccount(
    val requestId: UUID,
    val name: String,
    val kind: AccountKind,
    val bank: String?,
    val branch: String?,
    val accountNumber: String?,
    val openedOn: LocalDate,
    val opening: String,
    val overdrawn: Boolean,
) {
    fun details() = details(name, kind, bank, branch, accountNumber)

    fun openingOn(today: LocalDate) = Opening.of(openedOn, opening, overdrawn, today)
}

/**
 * Corpo da edição de uma conta: o cadastro inteiro, com a revisão lida. O dado bancário sem valor vai nulo: o que falta é recusado,
 * porque gravar a falta apagaria o que estava lá.
 */
data class EditedFinancialAccount(
    val name: String,
    val kind: AccountKind,
    @param:JsonProperty(required = true) val bank: String?,
    @param:JsonProperty(required = true) val branch: String?,
    @param:JsonProperty(required = true) val accountNumber: String?,
    val openedOn: LocalDate,
    val opening: String,
    val overdrawn: Boolean,
    val active: Boolean,
    val revision: Int,
) {
    fun editOn(today: LocalDate) = AccountEdit(
        details(name, kind, bank, branch, accountNumber),
        Opening.of(openedOn, opening, overdrawn, today),
        active,
        revision,
    )
}

/** Corpo da transferência. O [requestId] é como o de [NewFinancialAccount]. */
data class NewTransfer(
    val requestId: UUID,
    val fromAccountId: UUID,
    val toAccountId: UUID,
    val date: LocalDate,
    val amount: String,
    val description: String,
) {
    fun draft() =
        TransferDraft.of(FinancialAccountId(fromAccountId), FinancialAccountId(toAccountId), date, entryAmount(amount), description)
}

/** Corpo do estorno de uma transferência, com o dia dele. */
data class TransferReversal(val requestId: UUID, val date: LocalDate)

private fun details(name: String, kind: AccountKind, bank: String?, branch: String?, number: String?) =
    AccountDetails(AccountName.of(name), BankDetails.of(kind, bank, branch, number))

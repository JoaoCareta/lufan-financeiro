package finance.treasury.domain

import finance.shared.kernel.FIRST_REVISION
import finance.shared.kernel.Money
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.requireRevision
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import java.time.LocalDate

/**
 * Conta financeira: onde o dinheiro da empresa está. Ela não guarda o saldo, que é o inicial mais a soma dos lançamentos. Cada
 * comportamento devolve a conta que ela passa a ser.
 */
class FinancialAccount private constructor(
    val id: FinancialAccountId,
    val details: AccountDetails,
    val opening: Opening,
    val active: Boolean,
    val revision: Int,
) {
    private val name get() = details.name.text

    /** A conta como os outros contextos a citam. */
    val summary get() = FinancialAccountSummary(id, name, active)

    /**
     * A conta depois da edição. [balance] é o saldo dela agora, e [firstMovement], o dia do primeiro lançamento. Só fica inativa a conta
     * zerada: a que o estorno deixou inativa com saldo ainda se edita, desde que o saldo inicial não o mude para outro.
     */
    fun change(edit: AccountEdit, balance: Money, firstMovement: LocalDate?): FinancialAccount {
        requireRevision(revision, edit.revision)
        ensureNoConflict(firstMovement == null || edit.opening.date <= firstMovement) {
            "O saldo inicial não pode ser depois do primeiro movimento"
        }
        val next = balance - opening.amount + edit.opening.amount
        val untouched = !active && next == balance
        ensureNoConflict(edit.active || untouched || next == Money.ZERO) { "Zere o saldo antes de inativar a conta" }
        return FinancialAccount(id, edit.details, edit.opening, edit.active, revision + 1)
    }

    /** O nome é único na empresa, inclusive entre as contas inativas. */
    fun requireOwnName(accounts: List<FinancialAccount>) =
        ensureNoConflict(accounts.none { it.id != id && it.details.name.matches(details.name) }) { "Já existe uma conta com este nome" }

    /** A conta aceita um lançamento novo no dia [date]. O estorno não passa por aqui: a conta inativa o aceita. */
    fun requireEntry(date: LocalDate) {
        ensure(active) { "A conta $name está inativa" }
        ensure(date >= opening.date) { "A data é anterior ao saldo inicial da conta $name" }
    }

    /** O saldo, com a soma dos lançamentos ([movements]) contados até o momento que interessa. */
    fun balance(movements: Money): Money = opening.amount + movements

    /** O saldo inicial não é mais o que era em [prior]: muda todo saldo da conta, e por isso entra no histórico. */
    fun openingChanged(prior: FinancialAccount) = opening != prior.opening

    /** A edição para [next] tira a conta de uso. Entra no histórico, como a de um parceiro. */
    fun deactivatedBy(next: FinancialAccount) = active && !next.active

    /** Um pedido repetido com os mesmos dados devolve a conta já criada, desde que ela ainda não tenha sido editada. */
    fun replays(details: AccountDetails, opening: Opening) =
        revision == FIRST_REVISION && this.details == details && this.opening == opening

    /** O cadastro, o saldo inicial e a situação que a edição pede já são os desta conta. */
    fun replays(edit: AccountEdit) = details == edit.details && opening == edit.opening && active == edit.active

    companion object {
        fun register(id: FinancialAccountId, details: AccountDetails, opening: Opening) =
            FinancialAccount(id, details, opening, active = true, FIRST_REVISION)

        /** A conta como foi gravada. */
        fun stored(id: FinancialAccountId, details: AccountDetails, opening: Opening, active: Boolean, revision: Int) =
            FinancialAccount(id, details, opening, active, revision)

        /** A conta que o pedido cita: a que não foi [found] na empresa não se escolhe. */
        fun chosen(found: FinancialAccount?): FinancialAccount = ensureNotNull(found) { "Escolha uma conta da empresa" }
    }
}

/** A edição de quem leu a [revision] da conta: o cadastro inteiro, com o saldo inicial e a situação. */
data class AccountEdit(val details: AccountDetails, val opening: Opening, val active: Boolean, val revision: Int)

/** O que a empresa tem em todas as contas. */
fun totalOf(balances: Collection<Money>): Money = balances.fold(Money.ZERO, Money::plus)

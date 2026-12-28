package finance.treasury.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Money
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.treasury.api.CashEntry
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import java.time.LocalDate
import java.util.UUID

/**
 * Transferência entre duas contas da empresa: um registro e dois lançamentos, que não são receita nem despesa. O estorno é outra
 * transferência, no sentido contrário, que aponta para a original em [reverses].
 */
class Transfer private constructor(val id: UUID, val draft: TransferDraft, val reverses: UUID?) {
    /** A saída de uma conta ([outflow]) e a entrada na outra ([inflow]). */
    fun movements(outflow: MovementId, inflow: MovementId): List<Movement> =
        listOf(Triple(outflow, draft.from, Flow.OUTFLOW), Triple(inflow, draft.to, Flow.INFLOW)).map { (movement, account, flow) ->
            Movement.side(CashEntry(movement, account, draft.date, flow, draft.amount, draft.description), id)
        }

    /** O estorno, no dia [date]. [reversed]: outro já a estornou. A conta inativada depois dela o aceita. */
    fun reverse(reversal: UUID, date: LocalDate, today: LocalDate, reversed: Boolean): Transfer {
        ensureNoConflict(!reversed) { "Esta transferência já foi estornada" }
        requireReversible(isReversal = reverses != null, draft.date, date, today)
        return Transfer(reversal, draft.swapped(date), id)
    }

    /** Os lançamentos deste estorno: cada um desfaz um dos [originals], que são os da transferência estornada. */
    fun undo(originals: List<Movement>, today: LocalDate, newId: () -> MovementId): List<Movement> =
        originals.map { it.reverse(newId(), draft.date, today, reversed = false).within(id) }

    /** Um pedido repetido com os mesmos dados devolve a transferência já feita. */
    fun replays(draft: TransferDraft) = reverses == null && this.draft == draft

    /** O estorno que o pedido repetido quer: o da mesma transferência ([original]), no mesmo dia. */
    fun replays(original: Transfer, date: LocalDate) = reverses == original.id && draft.date == date

    companion object {
        /** Uma transferência nova entre as contas [from] e [to], que são as do [draft]. */
        fun register(id: UUID, draft: TransferDraft, from: FinancialAccount, to: FinancialAccount, today: LocalDate): Transfer {
            BusinessDate.of(draft.date, today)
            for (account in listOf(from, to)) account.requireEntry(draft.date)
            return Transfer(id, draft, null)
        }

        /** A transferência como foi gravada. */
        fun stored(id: UUID, draft: TransferDraft, reverses: UUID?) = Transfer(id, draft, reverses)
    }
}

/** O que uma pessoa informa sobre a transferência. Dois iguais pedem a mesma. */
@ConsistentCopyVisibility
data class TransferDraft private constructor(
    val from: FinancialAccountId,
    val to: FinancialAccountId,
    val date: LocalDate,
    val amount: Money,
    val description: String,
) {
    internal fun swapped(date: LocalDate) = copy(from = to, to = from, date = date)

    companion object {
        fun of(from: FinancialAccountId, to: FinancialAccountId, date: LocalDate, amount: Money, description: String): TransferDraft {
            ensure(from != to) { "Escolha duas contas diferentes" }
            return TransferDraft(from, to, date, positive(amount), describe(description))
        }
    }
}

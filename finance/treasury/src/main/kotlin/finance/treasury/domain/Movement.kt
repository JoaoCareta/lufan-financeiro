package finance.treasury.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Caps
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.moneyText
import finance.treasury.api.CashEntry
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import java.time.LocalDate
import java.util.UUID

/**
 * Lançamento do caixa. Não se altera nem se apaga: o que o desfaz é outro, no sentido contrário, que aponta para ele em [reverses].
 * [transfer] é a transferência de que ele é um dos dois lados.
 */
class Movement private constructor(private val entry: CashEntry, val transfer: UUID?, val reverses: MovementId?) {
    val id: MovementId get() = entry.movement
    val account: FinancialAccountId get() = entry.account
    val date: LocalDate get() = entry.date
    val flow: Flow get() = entry.flow

    /** Sempre positivo: o sentido está em [flow]. */
    val amount: Money get() = entry.amount
    val description: String get() = entry.description

    /** O valor como ele soma no saldo: a saída é negativa. */
    val signed: Money get() = if (flow == Flow.INFLOW) amount else Money.ZERO - amount

    /**
     * O lançamento que desfaz este, no dia [date]. [reversed]: outro já o desfez. O lado de uma transferência só se desfaz com o outro
     * ([Transfer.undo]): sozinho, o dinheiro sairia de uma conta sem voltar à outra.
     */
    fun reverse(reversal: MovementId, date: LocalDate, today: LocalDate, reversed: Boolean): Movement {
        ensureNoConflict(transfer == null) { "Este movimento é de uma transferência: estorne a transferência inteira" }
        ensureNoConflict(!reversed) { "Este movimento já foi estornado" }
        requireReversible(isReversal = reverses != null, this.date, date, today)
        return undone(reversal, date, transfer = null)
    }

    /** O lançamento contrário a este. A [transfer] é a que o faz, quando é o estorno de uma, que já conferiu a data. */
    internal fun undone(reversal: MovementId, date: LocalDate, transfer: UUID?): Movement {
        val opposite = if (flow == Flow.INFLOW) Flow.OUTFLOW else Flow.INFLOW
        return Movement(entry.copy(movement = reversal, date = date, flow = opposite), transfer, reverses = id)
    }

    companion object {
        /** Um lançamento novo na [account], que é a do [entry]. */
        fun record(entry: CashEntry, account: FinancialAccount, today: LocalDate): Movement {
            BusinessDate.of(entry.date, today)
            account.requireEntry(entry.date)
            return Movement(entry.copy(amount = positive(entry.amount), description = describe(entry.description)), null, null)
        }

        /** Um dos lados da [transfer], que já conferiu a data, as contas, o valor e a descrição. */
        internal fun side(entry: CashEntry, transfer: UUID) = Movement(entry, transfer, null)

        /** O lançamento como foi gravado: o sentido é o sinal do valor [signed]. */
        fun stored(
            id: MovementId,
            account: FinancialAccountId,
            date: LocalDate,
            signed: Money,
            description: String,
            transfer: UUID?,
            reverses: MovementId?,
        ): Movement {
            val entry = if (signed < Money.ZERO) {
                CashEntry(id, account, date, Flow.OUTFLOW, Money.ZERO - signed, description)
            } else {
                CashEntry(id, account, date, Flow.INFLOW, signed, description)
            }
            return Movement(entry, transfer, reverses)
        }
    }
}

private const val MOVEMENT_DESCRIPTION_MAX = 160

private const val NO_AMOUNT = "Informe um valor maior que zero, com até duas casas decimais"

/** O valor digitado de um lançamento. */
fun entryAmount(text: String): Money = positive(moneyText(text, Caps.DOCUMENT) { NO_AMOUNT })

internal fun positive(amount: Money): Money {
    ensure(amount > Money.ZERO) { NO_AMOUNT }
    return amount
}

internal fun describe(raw: String): String =
    Text.of(raw, MOVEMENT_DESCRIPTION_MAX) { "Informe uma descrição de até $MOVEMENT_DESCRIPTION_MAX caracteres" }

/** O que vale para o estorno de um lançamento e para o de uma transferência, feitos no dia [original]. */
internal fun requireReversible(isReversal: Boolean, original: LocalDate, date: LocalDate, today: LocalDate) {
    ensureNoConflict(!isReversal) { "Um estorno não pode ser estornado" }
    BusinessDate.of(date, today)
    ensure(date >= original) { "O estorno não pode ser anterior ao movimento" }
}

package finance.titles.domain

import finance.shared.kernel.FIRST_REVISION
import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.requireRevision
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.treasury.api.Flow
import java.time.LocalDate
import java.util.UUID

/** A situação do título, tirada do saldo e do cancelamento. O vencido continua em aberto: quem o diz é [Title.isOverdue]. */
enum class TitleStatus(override val key: String) : Keyed {
    OPEN("open"),
    SETTLED("settled"),
    CANCELLED("cancelled"),
    ;

    override fun toString() = key
}

/** A parcela [number] de [count]. O [plan] é a chave do pedido que lançou, a mesma em todas elas. */
data class Installment(val plan: UUID, val number: Int, val count: Int)

/**
 * Título da empresa: uma parcela a pagar ou a receber. Não muda depois de criado: cada comportamento devolve o título que ele passa a
 * ser. A [revision] conta as edições e o cancelamento, e a liquidação não: ela só muda o [balance].
 */
class Title private constructor(
    val id: TitleId,
    val kind: TitleKind,
    private val place: Installment,
    val details: TitleDetails,
    val balance: Money,
    val cancellation: String?,
    val revision: Int,
) {
    val plan: UUID get() = place.plan
    val installment: Int get() = place.number
    val installments: Int get() = place.count

    val status: TitleStatus
        get() = when {
            cancellation != null -> TitleStatus.CANCELLED
            balance == Money.ZERO -> TitleStatus.SETTLED
            else -> TitleStatus.OPEN
        }

    /** Para onde vai o dinheiro que liquida este título: o a receber entra no caixa, e o a pagar sai dele. */
    val flow: Flow get() = if (kind == TitleKind.RECEIVABLE) Flow.INFLOW else Flow.OUTFLOW

    /** O que vence [today] ainda não está vencido. */
    fun isOverdue(today: LocalDate): Boolean = status == TitleStatus.OPEN && details.dueDate < today

    /** Muda só esta parcela. O valor novo é também o saldo: com liquidação de pé, ele não muda. */
    fun change(edit: TitleEdit): Title {
        requireChangeable(edit.revision)
        val amount = edit.details.amount
        ensureNoConflict(amount == details.amount || !settled()) { "Estorne as liquidações antes de mudar o valor" }
        return Title(id, kind, place, edit.details, if (settled()) balance else amount, null, revision + 1)
    }

    /** O cancelado continua no cadastro, com o motivo, e deixa de contar nos totais. */
    fun cancel(reason: String, revision: Int): Title {
        requireChangeable(revision)
        val text = reasonOf(reason)
        ensureNoConflict(!settled()) { "Estorne as liquidações antes de cancelar" }
        return Title(id, kind, place, details, balance, text, this.revision + 1)
    }

    /** Baixa do saldo só o principal. Os juros, a multa e o desconto passam pelo caixa e não mudam o que se deve. */
    fun settle(draft: SettlementDraft): Title {
        requireStanding()
        val principal = draft.amounts.principal
        ensure(principal > Money.ZERO && principal <= balance) { principalUpTo(balance) }
        return Title(id, kind, place, details, balance - principal, null, revision)
    }

    /** O estorno devolve ao saldo o [principal] que a liquidação baixou. Com ela de pé, o título não se cancela. */
    fun restore(principal: Money) = Title(id, kind, place, details, balance + principal, cancellation, revision)

    /** O cancelamento repetido, com o mesmo motivo. */
    fun wasCancelledFor(reason: String) = cancellation == Text.clean(reason)

    /** O cadastro que a edição pede já é o deste título. O cancelamento também conta uma revisão, e o cancelado não a confirma. */
    fun replays(edit: TitleEdit) = cancellation == null && details == edit.details

    /** Há liquidação de pé: parte do valor, ou todo ele, já foi paga. */
    private fun settled() = balance < details.amount

    private fun requireChangeable(read: Int) {
        requireStanding()
        requireRevision(revision, read)
    }

    private fun requireStanding() = ensureNoConflict(cancellation == null) { "Este título foi cancelado" }

    companion object {
        internal fun issue(id: TitleId, kind: TitleKind, installment: Installment, details: TitleDetails) =
            Title(id, kind, installment, details, details.amount, null, FIRST_REVISION)

        /** O título como foi gravado. */
        fun stored(
            id: TitleId,
            kind: TitleKind,
            installment: Installment,
            details: TitleDetails,
            balance: Money,
            cancellation: String?,
            revision: Int,
        ) = Title(id, kind, installment, details, balance, cancellation, revision)
    }
}

private const val LONGEST_REASON = 500

/** O motivo de um cancelamento ou de um estorno, obrigatório. */
internal fun reasonOf(text: String) = Text.of(text, LONGEST_REASON) { "Informe o motivo com até $LONGEST_REASON caracteres" }

/** A edição de quem leu a [revision]: o título inteiro. */
data class TitleEdit(val details: TitleDetails, val revision: Int)

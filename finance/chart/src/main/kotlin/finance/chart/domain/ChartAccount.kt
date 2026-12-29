package finance.chart.domain

import finance.chart.api.ChartAccountId
import finance.shared.kernel.FIRST_REVISION
import finance.shared.kernel.requireRevision
import java.util.UUID

/**
 * Conta do plano: onde um título se classifica. Cada comportamento devolve a conta que ela passa a ser. O que depende do grupo ou
 * das vizinhas é conferido pelo [Chart].
 */
class ChartAccount private constructor(
    val id: ChartAccountId,
    private val details: AccountDetails,
    val active: Boolean,
    val revision: Int,
) {
    val group: UUID get() = details.group
    val code: ChartCode? get() = details.code
    val name: ChartName get() = details.name

    internal fun change(edit: AccountEdit): ChartAccount {
        requireRevision(revision, edit.revision)
        return ChartAccount(id, edit.details, edit.active, revision + 1)
    }

    /** A edição para [next] tira a conta de uso. Só essa entra no histórico. */
    fun deactivatedBy(next: ChartAccount) = active && !next.active

    /** Um pedido repetido com os mesmos dados devolve a conta já criada, desde que ela ainda não tenha sido editada. */
    fun replays(details: AccountDetails) = revision == FIRST_REVISION && this.details == details

    /** O cadastro e a situação que a edição pede já são os desta conta. */
    fun replays(edit: AccountEdit) = details == edit.details && active == edit.active

    companion object {
        internal fun register(id: ChartAccountId, details: AccountDetails) = ChartAccount(id, details, active = true, FIRST_REVISION)

        /** A conta como foi gravada. */
        fun stored(id: ChartAccountId, details: AccountDetails, active: Boolean, revision: Int) =
            ChartAccount(id, details, active, revision)
    }
}

/** O que uma pessoa informa sobre a conta, já conferido campo a campo. Dois iguais descrevem o mesmo cadastro. */
data class AccountDetails(val group: UUID, val code: ChartCode?, val name: ChartName)

/** A edição de quem leu a [revision] da conta: o cadastro inteiro, com a situação. */
data class AccountEdit(val details: AccountDetails, val active: Boolean, val revision: Int)

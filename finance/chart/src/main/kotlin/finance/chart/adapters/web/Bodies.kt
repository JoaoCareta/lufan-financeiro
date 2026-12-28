package finance.chart.adapters.web

import com.fasterxml.jackson.annotation.JsonProperty
import finance.chart.api.Nature
import finance.chart.domain.AccountDetails
import finance.chart.domain.AccountEdit
import finance.chart.domain.ChartCode
import finance.chart.domain.ChartName
import finance.chart.domain.GroupEdit
import java.util.UUID

/** Corpo do cadastro de um grupo. O [requestId] nasce na tela, um por grupo novo: o reenvio do mesmo pedido leva o mesmo. */
data class NewGroup(val requestId: UUID, val nature: Nature, val name: String)

/** Corpo da edição de um grupo, com a revisão lida. A natureza não muda, e por isso não vai. */
data class EditedGroup(val name: String, val active: Boolean, val revision: Int) {
    fun edit() = GroupEdit(ChartName.of(name), active, revision)
}

/** Corpo do cadastro de uma conta. O [requestId] é como o de [NewGroup]. */
data class NewAccount(val requestId: UUID, val groupId: UUID, val code: String?, val name: String) {
    fun details() = details(groupId, code, name)
}

/**
 * Corpo da edição de uma conta: o cadastro inteiro, com a revisão lida. O código vai nulo quando a conta não tem um: o que falta é
 * recusado, porque gravar a falta apagaria o que estava lá.
 */
data class EditedAccount(
    val groupId: UUID,
    @param:JsonProperty(required = true) val code: String?,
    val name: String,
    val active: Boolean,
    val revision: Int,
) {
    fun edit() = AccountEdit(details(groupId, code, name), active, revision)
}

private fun details(group: UUID, code: String?, name: String) = AccountDetails(group, ChartCode.optional(code), ChartName.of(name))

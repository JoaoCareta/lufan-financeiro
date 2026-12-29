package finance.chart.domain

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.ensureNotNull
import java.util.UUID

/** A árvore inteira da empresa, lida sob a trava: toda regra que olha os vizinhos mora aqui. */
class Chart(val groups: List<ChartGroup>, val accounts: List<ChartAccount>) {
    fun registerGroup(id: UUID, nature: Nature, name: ChartName): ChartGroup = ChartGroup.register(id, nature, name).also(::requireOwnName)

    /** O grupo inativo continua no plano, e as contas dele deixam de ser oferecidas. */
    fun changeGroup(group: ChartGroup, edit: GroupEdit): ChartGroup = group.change(edit).also(::requireOwnName)

    fun registerAccount(id: ChartAccountId, details: AccountDetails): ChartAccount {
        activeGroup(details.group)
        return ChartAccount.register(id, details).also(::requireOwnKeys)
    }

    /** A conta que fica no grupo é editada mesmo com ele inativo; a que muda de grupo leva junto o que já classifica. */
    fun changeAccount(account: ChartAccount, edit: AccountEdit): ChartAccount {
        val next = account.change(edit)
        if (next.group != account.group) {
            ensure(activeGroup(next.group).nature == groupOf(account).nature) { "A conta só muda para um grupo da mesma natureza" }
        }
        return next.also(::requireOwnKeys)
    }

    /** As contas entre os [ids], como os outros contextos as citam. */
    fun summaries(ids: Set<ChartAccountId>): Map<ChartAccountId, ChartAccountSummary> =
        accounts.filter { it.id in ids }.associate { account ->
            val group = groupOf(account)
            account.id to ChartAccountSummary(
                id = account.id,
                code = account.code?.text,
                name = account.name.text,
                groupName = group.name.text,
                nature = group.nature,
                usable = account.active && group.active,
            )
        }

    private fun groupOf(account: ChartAccount) = groups.single { it.id == account.group }

    private fun activeGroup(id: UUID): ChartGroup = ensureNotNull(groups.find { it.id == id && it.active }) { "Escolha um grupo ativo" }

    private fun requireOwnName(group: ChartGroup) =
        ensureNoConflict(groups.none { it.id != group.id && it.nature == group.nature && it.name.matches(group.name) }) {
            "Já existe um grupo com este nome"
        }

    /** O nome é único no grupo, e o código, na empresa, inclusive entre as contas inativas. */
    private fun requireOwnKeys(account: ChartAccount) {
        val others = accounts.filter { it.id != account.id }
        ensureNoConflict(others.none { it.group == account.group && it.name.matches(account.name) }) {
            "Já existe uma conta com este nome neste grupo"
        }
        ensureNoConflict(account.code == null || others.none { it.code == account.code }) { "Já existe uma conta com este código" }
    }
}

package finance.chart.application

import finance.chart.api.Nature
import finance.chart.domain.Chart
import finance.chart.domain.ChartAccount
import finance.chart.domain.ChartGroup
import java.util.UUID

/** O plano de contas como a API o devolve: os grupos na ordem da tela, cada um com as contas dele. */
data class ChartView(val groups: List<ChartBranchView>) {
    companion object {
        fun of(chart: Chart): ChartView {
            val accounts = chart.accounts.groupBy { it.group }
            return ChartView(
                chart.groups.map { ChartBranchView(ChartGroupView.of(it), accounts[it.id].orEmpty().map(ChartAccountView::of)) },
            )
        }
    }
}

/** Um grupo e as contas dele. */
data class ChartBranchView(val group: ChartGroupView, val accounts: List<ChartAccountView>)

data class ChartGroupView(val id: UUID, val nature: Nature, val name: String, val active: Boolean, val revision: Int) {
    companion object {
        fun of(group: ChartGroup) = ChartGroupView(group.id, group.nature, group.name.text, group.active, group.revision)
    }
}

data class ChartAccountView(val id: UUID, val groupId: UUID, val code: String?, val name: String, val active: Boolean, val revision: Int) {
    companion object {
        fun of(account: ChartAccount) =
            ChartAccountView(account.id.value, account.group, account.code?.text, account.name.text, account.active, account.revision)
    }
}

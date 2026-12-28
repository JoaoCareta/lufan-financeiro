package finance.chart.application

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccounts
import finance.shared.kernel.CompanyId
import org.springframework.stereotype.Service

/** As contas para os outros contextos. O plano é pequeno: a árvore vem inteira, e o domínio diz quais contas são utilizáveis. */
@Service
class PublishedChartAccounts(private val charts: ChartRepository) : ChartAccounts {
    override fun summaries(company: CompanyId, ids: Set<ChartAccountId>) = charts.chart(company).summaries(ids)
}

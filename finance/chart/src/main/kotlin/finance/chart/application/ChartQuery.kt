package finance.chart.application

import finance.access.api.CompanyAccess
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** O plano de contas para a tela, com a consulta já conferida na concessão ([CompanyAccess]). */
@Service
@Transactional(readOnly = true)
class ChartQuery(private val charts: ChartRepository) {
    fun chart(access: CompanyAccess) = ChartView.of(charts.chart(access.company))
}

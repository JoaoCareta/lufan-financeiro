package finance.chart.adapters.persistence

import finance.access.api.RecordNames
import finance.shared.adapters.persistence.namesOf
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

/** Os grupos e as contas do plano que o histórico cita. */
@Repository
class JdbcChartNames(private val db: JdbcTemplate) : RecordNames {
    override fun names(company: CompanyId, ids: Set<UUID>): Map<UUID, String> =
        db.namesOf(company, ids, "select id,name from chart_group", "select id,name from chart_account")
}

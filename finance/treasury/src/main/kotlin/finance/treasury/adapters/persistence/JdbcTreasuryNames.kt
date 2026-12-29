package finance.treasury.adapters.persistence

import finance.access.api.RecordNames
import finance.shared.adapters.persistence.namesOf
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

/** As contas financeiras que o histórico cita, pelo nome, e as transferências, pela descrição. */
@Repository
class JdbcTreasuryNames(private val db: JdbcTemplate) : RecordNames {
    override fun names(company: CompanyId, ids: Set<UUID>): Map<UUID, String> =
        db.namesOf(company, ids, "select id,name from financial_account", "select id,description from treasury_transfer")
}

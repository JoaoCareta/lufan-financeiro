package finance.parties.adapters.persistence

import finance.access.api.RecordNames
import finance.shared.adapters.persistence.namesOf
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

/** Os parceiros que o histórico cita. */
@Repository
class JdbcPartyNames(private val db: JdbcTemplate) : RecordNames {
    override fun names(company: CompanyId, ids: Set<UUID>): Map<UUID, String> = db.namesOf(company, ids, "select id,name from party")
}

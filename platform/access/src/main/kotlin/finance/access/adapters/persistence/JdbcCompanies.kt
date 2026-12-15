package finance.access.adapters.persistence

import finance.access.application.CompanyRepository
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.ZoneId

@Repository
class JdbcCompanies(private val db: JdbcTemplate) : CompanyRepository {
    override fun timeZone(company: CompanyId): ZoneId =
        ZoneId.of(db.one("select time_zone from company where id=?", String::class.java, company.value))

    override fun lock(company: CompanyId) {
        db.queryForList("select id from company where id=? for update", String::class.java, company.value)
    }

    override fun lockGroup(company: CompanyId) {
        db.queryForList(
            "select id from business_group where id=(select group_id from company where id=?) for update",
            String::class.java,
            company.value,
        )
    }
}

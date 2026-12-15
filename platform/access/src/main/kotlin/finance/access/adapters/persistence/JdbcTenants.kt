package finance.access.adapters.persistence

import finance.access.application.TenantRepository
import finance.access.domain.TenantAddress
import finance.access.domain.TenantLogin
import finance.shared.adapters.persistence.one
import finance.shared.web.TrustedIssuers
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

/** Clientes da instalação. Um cliente suspenso some da lista na hora, e com ele o emissor e todas as contas do grupo. */
@Repository
class JdbcTenants(private val db: JdbcTemplate) :
    TrustedIssuers,
    TenantRepository {
    override fun jwks(issuer: String): String? = active(issuer)?.first

    override fun realm(issuer: String): String? = active(issuer)?.second

    /** As chaves e o realm do emissor. Grupos que dividem o emissor dividem os dois: basta a linha de um deles. */
    private fun active(issuer: String): Pair<String, String>? = db.query(
        "select jwks_uri,realm from tenant where issuer=? and suspended_at is null order by group_id limit 1",
        { row, _ -> row.getString(1) to row.getString(2) },
        issuer,
    ).firstOrNull()

    override fun addresses(): List<TenantAddress> = db.query(
        "select t.web_host,g.name,t.realm from tenant t join business_group g on g.id=t.group_id where t.suspended_at is null",
    ) { row, _ -> TenantAddress(row.getString(1), TenantLogin(row.getString(2), row.getString(3))) }

    override fun count(): Int = db.one("select count(*) from tenant", Int::class.java)
}

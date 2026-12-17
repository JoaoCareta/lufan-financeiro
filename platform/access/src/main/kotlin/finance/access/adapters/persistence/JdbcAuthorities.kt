package finance.access.adapters.persistence

import finance.access.application.AuthorityRepository
import finance.access.domain.Authority
import finance.access.domain.CompanyEntry
import finance.access.domain.Decision
import finance.access.domain.PersonRule
import finance.access.domain.SignedAccount
import finance.shared.adapters.persistence.ALPHABETICAL
import finance.shared.adapters.persistence.placeholders
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.stored
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.util.UUID

@Repository
class JdbcAuthorities(private val db: JdbcTemplate) : AuthorityRepository {
    /** A conta só vale com o emissor do cliente do próprio grupo. */
    override fun account(actor: Actor): SignedAccount? = db.query(
        """select a.id,a.name from account a
            join tenant t on t.group_id=a.group_id and t.issuer=a.issuer and t.suspended_at is null
            where a.issuer=? and a.subject=? and a.removed_at is null""",
        { row, _ -> SignedAccount(row.getObject(1, UUID::class.java), row.getString(2)) },
        actor.issuer,
        actor.subject,
    ).firstOrNull()

    override fun companies(account: UUID): List<CompanyEntry> = db.query(
        """select c.id,c.name,g.name,c.time_zone from user_policy p
            join company c on c.id=p.company_id join business_group g on g.id=c.group_id
            where p.account_id=? order by c.name $ALPHABETICAL,c.id""",
        { row, _ -> CompanyEntry(CompanyId(row.getString(1)), row.getString(2), row.getString(3), row.getString(4)) },
        account,
    )

    /** Três leituras, uma por fonte, cada uma para todas as [companies] de uma vez. */
    override fun authorities(account: UUID, companies: Collection<CompanyId>): Map<CompanyId, Authority> {
        if (companies.isEmpty()) return emptyMap()
        val rules = db.byCompany(
            """select company_id,permission_key,decision from person_rule
                where account_id=? and company_id in (:companies) order by permission_key""",
            account,
            companies,
        ) { PersonRule(it.getString(2), stored<Decision>(it.getString(3))) }
        val profiles = db.byCompany(
            """select p.company_id,r.permission_key from user_policy p join access_profile_right r on r.profile_id=p.profile_id
                where p.account_id=? and p.company_id in (:companies)""",
            account,
            companies,
        ) { it.getString(2) }
        return db.byCompany(
            "select company_id,group_id,administrator from user_policy where account_id=? and company_id in (:companies)",
            account,
            companies,
        ) { GroupId(it.getString(2)) to it.getBoolean(3) }.mapValues { (company, policies) ->
            val (group, administrator) = policies.single()
            Authority(account, group, administrator, rules[company].orEmpty(), profiles[company].orEmpty().toSet())
        }
    }
}

/** As linhas de [sql], com a empresa na primeira coluna e as [companies] em `(:companies)`, por empresa. São as da conta, poucas. */
private fun <T> JdbcTemplate.byCompany(
    sql: String,
    account: UUID,
    companies: Collection<CompanyId>,
    value: (ResultSet) -> T,
): Map<CompanyId, List<T>> = query(
    sql.replace(":companies", placeholders(companies)),
    { row, _ -> CompanyId(row.getString(1)) to value(row) },
    account,
    *companies.map { it.value }.toTypedArray(),
).groupBy({ it.first }, { it.second })

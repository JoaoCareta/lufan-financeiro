package finance.access.adapters.persistence

import finance.access.application.PersonPolicyRepository
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.placeholders
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcPersonPolicies(private val db: JdbcTemplate) : PersonPolicyRepository {
    override fun create(company: CompanyId, account: UUID, input: PersonInput) {
        db.update(
            """insert into user_policy(company_id,group_id,account_id,administrator,profile_id)
                select id,group_id,?,?,? from company where id=?""",
            account,
            input.administrator,
            input.profileId,
            company.value,
        )
        insertRules(company, account, input.rules)
    }

    override fun update(company: CompanyId, account: UUID, input: PersonInput) {
        db.update(
            "update user_policy set administrator=?,profile_id=?,revision=revision+1 where company_id=? and account_id=?",
            input.administrator,
            input.profileId,
            company.value,
            account,
        )
        db.update("delete from person_rule where company_id=? and account_id=?", company.value, account)
        insertRules(company, account, input.rules)
    }

    private fun insertRules(company: CompanyId, account: UUID, rules: List<PersonRule>) {
        db.batchUpdate(
            "insert into person_rule(company_id,account_id,permission_key,decision) values(?,?,?,?)",
            rules.map { arrayOf<Any>(company.value, account, it.key, it.decision.key) },
        )
    }

    override fun advanceOthers(company: CompanyId, account: UUID) {
        db.update("update user_policy set revision=revision+1 where account_id=? and company_id<>?", account, company.value)
    }

    override fun companiesOf(account: UUID): List<CompanyId> =
        db.query("select company_id from user_policy where account_id=?", { row, _ -> CompanyId(row.getString(1)) }, account)

    override fun administratorAnywhere(account: UUID) =
        db.one("select count(*) from user_policy where account_id=? and administrator", Int::class.java, account) > 0

    override fun administrators(companies: Collection<CompanyId>): Map<CompanyId, Set<UUID>> = db.query(
        """select p.company_id,p.account_id from user_policy p join account a on a.id=p.account_id and a.removed_at is null
            where p.administrator and p.company_id in (${placeholders(companies)})""",
        { row, _ -> CompanyId(row.getString(1)) to row.getObject(2, UUID::class.java) },
        *companies.map { it.value }.toTypedArray(),
    ).groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
}

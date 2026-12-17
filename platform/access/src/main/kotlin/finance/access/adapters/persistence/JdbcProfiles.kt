package finance.access.adapters.persistence

import finance.access.application.ProfileRepository
import finance.access.domain.AdminProfile
import finance.access.domain.ProfileInput
import finance.shared.adapters.persistence.ALPHABETICAL
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcProfiles(private val db: JdbcTemplate) : ProfileRepository {
    override fun profiles(company: CompanyId): List<AdminProfile> = db.profiles("f.company_id=?", company.value)

    override fun profile(company: CompanyId, id: UUID): AdminProfile? =
        db.profiles("f.company_id=? and f.id=?", company.value, id).firstOrNull()

    override fun exists(id: UUID) = db.one("select count(*) from access_profile where id=?", Int::class.java, id) > 0

    override fun create(company: CompanyId, id: UUID, input: ProfileInput) {
        db.update(
            "insert into access_profile(id,company_id,name,description) values(?,?,?,?)",
            id,
            company.value,
            input.trimmedName,
            input.trimmedDescription,
        )
        insertRights(id, input.rights)
    }

    override fun update(company: CompanyId, id: UUID, input: ProfileInput) {
        db.update(
            "update access_profile set name=?,description=?,revision=revision+1 where company_id=? and id=?",
            input.trimmedName,
            input.trimmedDescription,
            company.value,
            id,
        )
        db.update("delete from access_profile_right where profile_id=?", id)
        insertRights(id, input.rights)
        db.update("update user_policy set revision=revision+1 where company_id=? and profile_id=?", company.value, id)
    }

    private fun insertRights(id: UUID, rights: Set<String>) {
        db.batchUpdate("insert into access_profile_right(profile_id,permission_key) values(?,?)", rights.map { arrayOf<Any>(id, it) })
    }

    override fun remove(company: CompanyId, id: UUID) {
        db.update(
            """insert into removed_record(kind,company_id,record_id,snapshot)
                select 'profile',f.company_id,f.id,json_object('name',f.name,'description',f.description,'revision',f.revision,
                    'rights',(select json_arrayagg(r.permission_key) from access_profile_right r where r.profile_id=f.id),
                    'people',(select json_arrayagg(p.account_id) from user_policy p where p.company_id=f.company_id and p.profile_id=f.id))
                from access_profile f where f.company_id=? and f.id=?""",
            company.value,
            id,
        )
        db.update("update user_policy set profile_id=null,revision=revision+1 where company_id=? and profile_id=?", company.value, id)
        db.update("delete from access_profile where company_id=? and id=?", company.value, id)
    }
}

/** Os perfis que [condition] escolhe, com os direitos e quantas pessoas os usam: duas consultas, sejam quantos forem. */
private fun JdbcTemplate.profiles(condition: String, vararg keys: Any): List<AdminProfile> {
    val rights = query(
        """select r.profile_id,r.permission_key from access_profile_right r join access_profile f on f.id=r.profile_id
            where $condition order by r.permission_key""",
        { row, _ -> row.getObject(1, UUID::class.java) to row.getString(2) },
        *keys,
    ).groupBy({ it.first }, { it.second })
    return query(
        """select f.id,f.name,f.description,f.revision,
            (select count(*) from user_policy p where p.company_id=f.company_id and p.profile_id=f.id)
            from access_profile f where $condition order by f.name $ALPHABETICAL,f.id""",
        { row, _ ->
            val id = row.getObject(1, UUID::class.java)
            AdminProfile(id, row.getString(2), row.getString(3), rights[id].orEmpty().toSet(), row.getInt(4), row.getInt(5))
        },
        *keys,
    )
}

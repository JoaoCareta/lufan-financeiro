package finance.access.adapters.persistence

import finance.access.application.AccountRepository
import finance.access.domain.IdentityChange
import finance.access.domain.PersonEntry
import finance.access.domain.PersonInput
import finance.access.domain.PersonRecord
import finance.shared.adapters.persistence.ALPHABETICAL
import finance.shared.adapters.persistence.FilteredQuery
import finance.shared.adapters.persistence.IN_CHUNK
import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.placeholders
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Page
import finance.shared.kernel.Shown
import finance.shared.kernel.pageCursor
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.Base64
import java.util.UUID

@Repository
class JdbcAccounts(private val db: JdbcTemplate) : AccountRepository {
    override fun page(company: CompanyId, search: String?, cursor: String?): Page<PersonEntry> {
        // O nome vai no cursor em Base64: ele pode conter o separador `~`.
        val after = pageCursor(cursor, 2) { listOf(String(Base64.getUrlDecoder().decode(it[0])), UUID.fromString(it[1])) }
        val (sql, args) = FilteredQuery(
            """select a.id,a.name,a.directory_login,p.administrator,p.profile_id from user_policy p
                join account a on a.id=p.account_id where p.company_id=?""",
            company.value,
        )
            .containing("concat_ws(' ',a.name,a.directory_login)", search)
            .andAll("(a.name $ALPHABETICAL,a.id)>(?,?)", after)
            .page("a.name $ALPHABETICAL,a.id", Page.SIZE + 1)
        val rows = db.query(
            sql,
            { row, _ ->
                PersonEntry(
                    row.getObject(1, UUID::class.java),
                    row.getString(2),
                    row.getString(3),
                    row.getBoolean(4),
                    row.getObject(5, UUID::class.java),
                )
            },
            *args,
        )
        return Page.of(rows) { listOf(Base64.getUrlEncoder().withoutPadding().encodeToString(it.name.toByteArray()), it.id) }
    }

    override fun person(company: CompanyId, account: UUID): PersonRecord? = db.query(
        """select a.name,a.directory_login,a.email,p.profile_id,p.revision from user_policy p
            join account a on a.id=p.account_id where p.company_id=? and p.account_id=?""",
        { row, _ ->
            PersonRecord(
                account,
                row.getString(1),
                row.getString(2),
                row.getString(3).orEmpty(),
                row.getObject(4, UUID::class.java),
                row.getInt(5),
            )
        },
        company.value,
        account,
    ).firstOrNull()

    override fun names(group: GroupId, ids: Set<UUID>): Map<UUID, Shown.Account> = ids.chunked(IN_CHUNK).flatMap { chunk ->
        db.query(
            "select id,name,removed_at is not null from account where group_id=? and id in (${placeholders(chunk)})",
            { row, _ -> row.getObject(1, UUID::class.java) to Shown.Account(row.getString(2), row.getBoolean(3)) },
            group.value,
            *chunk.toTypedArray(),
        )
    }.toMap()

    override fun exists(account: UUID) = db.one("select count(*) from account where id=?", Int::class.java, account) > 0

    override fun loginTaken(issuer: String, login: String, account: UUID) = db.one(
        "select count(*) from account where issuer=? and directory_login=? and id<>?",
        Int::class.java,
        issuer,
        login,
        account,
    ) > 0

    override fun identity(account: UUID): Actor =
        db.one("select issuer,subject from account where id=?", { row, _ -> Actor(row.getString(1), row.getString(2)) }, account)

    override fun create(account: UUID, group: GroupId, identity: Actor, input: PersonInput) {
        db.update(
            "insert into account(id,group_id,issuer,subject,name,directory_login,email) values(?,?,?,?,?,?,nullif(?,''))",
            account,
            group.value,
            identity.issuer,
            identity.subject,
            input.trimmedName,
            input.trimmedLogin,
            input.trimmedEmail,
        )
    }

    override fun rename(account: UUID, change: IdentityChange) {
        db.update(
            "update account set name=?,directory_login=?,email=? where id=?",
            change.name,
            change.login,
            change.storedEmail,
            account,
        )
    }

    override fun remove(account: UUID) {
        db.update(
            """insert into removed_record(kind,record_id,snapshot)
                select 'account',a.id,json_object('name',a.name,'login',a.directory_login,'email',a.email,
                    'policies',(select json_arrayagg(json_object('company',p.company_id,'administrator',p.administrator is true,
                        'profile',p.profile_id,'revision',p.revision)) from user_policy p where p.account_id=a.id),
                    'rules',(select json_arrayagg(json_object('company',r.company_id,'permission',r.permission_key,
                        'decision',r.decision)) from person_rule r where r.account_id=a.id))
                from account a where a.id=?""",
            account,
        )
        db.update("delete from user_policy where account_id=?", account)
        db.update("update account set removed_at=utc_timestamp(6),directory_login=null,email=null where id=?", account)
    }
}

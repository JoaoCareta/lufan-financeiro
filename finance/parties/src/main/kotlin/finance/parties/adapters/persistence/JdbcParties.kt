package finance.parties.adapters.persistence

import finance.parties.api.PartyId
import finance.parties.api.PartyRole
import finance.parties.api.PartySummary
import finance.parties.application.PartyRepository
import finance.parties.domain.Contacts
import finance.parties.domain.Party
import finance.parties.domain.PartyDetails
import finance.parties.domain.PartyFilter
import finance.parties.domain.PartyName
import finance.parties.domain.PartyRoles
import finance.parties.domain.TaxDocument
import finance.shared.adapters.persistence.FilteredQuery
import finance.shared.adapters.persistence.IN_CHUNK
import finance.shared.adapters.persistence.nameCursor
import finance.shared.adapters.persistence.placeholders
import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.shared.kernel.stored
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcParties(private val db: JdbcTemplate) : PartyRepository {
    override fun page(company: CompanyId, filter: PartyFilter, cursor: String?): Page<Party> {
        val (sql, args) = FilteredQuery("$PARTIES where p.company_id=?", company.value)
            .containingAny("p.name" to filter.name, "p.document" to filter.document)
            .and("p.active=?", filter.active)
            .and("exists (select 1 from party_role h where h.company_id=p.company_id and h.party_id=p.id and h.role=?)", filter.role?.key)
            .pageByName("p.name", "p.id", cursor)
        return Page.of(db.query(sql, PARTY, *args)) { nameCursor(it.details.name.text, it.id.value) }
    }

    override fun find(company: CompanyId, id: PartyId): Party? = one("p.id=?", company, id.value)

    override fun createdBy(company: CompanyId, request: UUID): Party? = one("p.request_id=?", company, request)

    private fun one(condition: String, company: CompanyId, key: UUID): Party? =
        db.query("$PARTIES where p.company_id=? and $condition", PARTY, company.value, key).firstOrNull()

    override fun holder(company: CompanyId, document: TaxDocument): PartyId? = db.query(
        "select id from party where company_id=? and document=?",
        { row, _ -> PartyId(row.getObject(1, UUID::class.java)) },
        company.value,
        document.text,
    ).firstOrNull()

    override fun summaries(company: CompanyId, ids: Set<PartyId>): Map<PartyId, PartySummary> = ids.chunked(IN_CHUNK).flatMap { chunk ->
        db.query(
            "select p.id,p.name,$ROLES,p.active from party p where p.company_id=? and p.id in (${placeholders(chunk)})",
            { row, _ ->
                PartySummary(
                    PartyId(row.getObject(1, UUID::class.java)),
                    row.getString(2),
                    roles(row.getString(3)).toSet(),
                    row.getBoolean(4),
                )
            },
            company.value,
            *chunk.map { it.value }.toTypedArray(),
        )
    }.associateBy { it.id }

    override fun create(company: CompanyId, party: Party, request: UUID) {
        val (name, _, document, contacts) = party.details
        db.update(
            """insert into party(company_id,id,name,document,email,phone,address,active,revision,request_id)
                values(?,?,?,?,?,?,?,?,?,?)""",
            company.value,
            party.id.value,
            name.text,
            document?.text,
            contacts.email,
            contacts.phone,
            contacts.address,
            party.active,
            party.revision,
            request,
        )
        insertRoles(company, party)
    }

    override fun update(company: CompanyId, party: Party) {
        val (name, _, document, contacts) = party.details
        db.update(
            "update party set name=?,document=?,email=?,phone=?,address=?,active=?,revision=? where company_id=? and id=?",
            name.text,
            document?.text,
            contacts.email,
            contacts.phone,
            contacts.address,
            party.active,
            party.revision,
            company.value,
            party.id.value,
        )
        db.update("delete from party_role where company_id=? and party_id=?", company.value, party.id.value)
        insertRoles(company, party)
    }

    private fun insertRoles(company: CompanyId, party: Party) {
        db.batchUpdate(
            "insert into party_role(company_id,party_id,role) values(?,?,?)",
            party.details.roles.all.map { arrayOf<Any>(company.value, party.id.value, it.key) },
        )
    }
}

/** Os papéis do parceiro numa coluna só: a lista inteira sai de uma consulta. */
private const val ROLES = "(select group_concat(r.role) from party_role r where r.company_id=p.company_id and r.party_id=p.id)"

private const val PARTIES = "select p.id,p.name,$ROLES,p.document,p.email,p.phone,p.address,p.active,p.revision from party p"

private val PARTY = RowMapper { row, _ ->
    val id = row.getObject(1, UUID::class.java)
    rehydrated(id) {
        Party.stored(
            PartyId(id),
            PartyDetails(
                PartyName.of(row.getString(2)),
                PartyRoles.of(roles(row.getString(3))),
                TaxDocument.optional(row.getString(4)),
                Contacts.of(row.getString(5), row.getString(6), row.getString(7)),
            ),
            row.getBoolean(8),
            row.getInt(9),
        )
    }
}

private fun roles(keys: String?): List<PartyRole> = keys.orEmpty().split(',').map { stored<PartyRole>(it) }

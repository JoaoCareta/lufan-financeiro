package finance.titles.adapters.persistence

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.adapters.persistence.FilteredQuery
import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.shared.kernel.pageCursor
import finance.shared.kernel.stored
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.application.TitleRepository
import finance.titles.application.TitleTotals
import finance.titles.domain.Installment
import finance.titles.domain.Title
import finance.titles.domain.TitleDetails
import finance.titles.domain.TitleFilter
import finance.titles.domain.TitleStatus
import finance.titles.domain.TitleText
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** A lista e os totais vão pelo `ix_title_company_id_kind_due_date_id`. O cursor se compara coluna a coluna. */
@Repository
class JdbcTitles(private val db: JdbcTemplate) : TitleRepository {
    override fun page(company: CompanyId, kind: TitleKind, filter: TitleFilter, cursor: String?): Page<Title> {
        val after = pageCursor(cursor, 2) { LocalDate.parse(it[0]) to UUID.fromString(it[1]) }
        val (sql, args) = filtered(TITLES, company, kind, filter)
            .andAll("t.due_date>=? and (t.due_date>? or t.id>?)", after?.let { (due, id) -> listOf(due, due, id) })
            .page("t.due_date,t.id", Page.SIZE + 1)
        return Page.of(db.query(sql, TITLE, *args)) { listOf(it.details.dueDate, it.id.value) }
    }

    override fun totals(company: CompanyId, kind: TitleKind, filter: TitleFilter): TitleTotals {
        val (sql, args) = filtered(TOTALS, company, kind, filter).whole()
        return db.one(sql, { row, _ -> TitleTotals(row.getInt(1), Money.of(row.getBigDecimal(2)), Money.of(row.getBigDecimal(3))) }, *args)
    }

    private fun filtered(select: String, company: CompanyId, kind: TitleKind, filter: TitleFilter) =
        FilteredQuery("$select where t.company_id=? and t.kind=?", company.value, kind.key)
            .containingAny("t.description" to filter.text, "t.document" to filter.text)
            .andAll(filter.status?.let(CONDITIONS::getValue).orEmpty(), filter.status?.let { emptyList() })
            .and("$OPEN and t.due_date<?", filter.dueBefore)
            .and("t.due_date>=?", filter.due.from)
            .and("t.due_date<=?", filter.due.until)
            .and("t.party_id=?", filter.party?.value)
            .and("t.account_id=?", filter.account?.value)

    override fun find(company: CompanyId, kind: TitleKind, id: TitleId): Title? =
        db.query("$TITLES where t.company_id=? and t.id=? and t.kind=?", TITLE, company.value, id.value, kind.key).firstOrNull()

    override fun issuedBy(company: CompanyId, plan: UUID): List<Title> =
        db.query("$TITLES where t.company_id=? and t.plan_id=? order by t.installment", TITLE, company.value, plan)

    override fun create(company: CompanyId, titles: List<Title>) {
        db.batchUpdate(
            """insert into title(company_id,id,plan_id,installment,installments,kind,party_id,account_id,description,document,note,
                competence,due_date,amount,balance,cancellation_reason,revision) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            titles.map {
                arrayOf<Any?>(company.value, it.id.value, it.plan, it.installment, it.installments, it.kind.key, *columns(it))
            },
        )
    }

    override fun update(company: CompanyId, title: Title) {
        db.update(
            """update title set party_id=?,account_id=?,description=?,document=?,note=?,competence=?,due_date=?,amount=?,balance=?,
                cancellation_reason=?,revision=? where company_id=? and id=?""",
            *columns(title),
            company.value,
            title.id.value,
        )
    }

    override fun lower(company: CompanyId, id: TitleId, principal: Money) {
        val value = principal.amount
        val lowered = db.update(
            "update title set balance=balance-? where company_id=? and id=? and balance>=?",
            value,
            company.value,
            id.value,
            value,
        ) == 1
        check(lowered) { "Saldo menor que o principal: $id" }
    }

    override fun raise(company: CompanyId, id: TitleId, principal: Money) {
        val value = principal.amount
        val raised = db.update(
            "update title set balance=balance+? where company_id=? and id=? and balance+?<=amount",
            value,
            company.value,
            id.value,
            value,
        ) == 1
        check(raised) { "Saldo maior que o valor: $id" }
    }

    /** O que a edição e o cancelamento podem mudar, na ordem das colunas. */
    private fun columns(title: Title): Array<Any?> {
        val details = title.details
        return arrayOf(
            details.party?.value,
            details.account.value,
            details.description,
            details.document,
            details.note,
            details.competence.atDay(1),
            details.dueDate,
            details.amount.amount,
            title.balance.amount,
            title.cancellation,
            title.revision,
        )
    }
}

private const val OPEN = "t.cancellation_reason is null and t.balance>0"

/** Cada situação como condição sobre as colunas: o banco guarda só o saldo e o motivo do cancelamento. */
private val CONDITIONS = mapOf(
    TitleStatus.OPEN to OPEN,
    TitleStatus.SETTLED to "t.cancellation_reason is null and t.balance=0",
    TitleStatus.CANCELLED to "t.cancellation_reason is not null",
)

private const val TITLES =
    """select t.id,t.plan_id,t.installment,t.installments,t.kind,t.party_id,t.account_id,t.description,t.document,t.note,t.competence,
        t.due_date,t.amount,t.balance,t.cancellation_reason,t.revision from title t"""

private const val TOTALS =
    """select count(*),coalesce(sum(if(t.cancellation_reason is null,t.amount,0)),0),
        coalesce(sum(if(t.cancellation_reason is null,t.balance,0)),0) from title t"""

private val TITLE = RowMapper { row, _ ->
    val id = row.getObject("id", UUID::class.java)
    rehydrated(id) {
        Title.stored(
            TitleId(id),
            stored<TitleKind>(row.getString("kind")),
            Installment(row.getObject("plan_id", UUID::class.java), row.getInt("installment"), row.getInt("installments")),
            TitleDetails.of(
                row.getObject("party_id", UUID::class.java)?.let(::PartyId),
                ChartAccountId(row.getObject("account_id", UUID::class.java)),
                TitleText.of(row.getString("description"), row.getString("document"), row.getString("note")),
                YearMonth.from(row.getObject("competence", LocalDate::class.java)),
                row.getObject("due_date", LocalDate::class.java),
                Money.of(row.getBigDecimal("amount")),
            ),
            Money.of(row.getBigDecimal("balance")),
            row.getString("cancellation_reason"),
            row.getInt("revision"),
        )
    }
}

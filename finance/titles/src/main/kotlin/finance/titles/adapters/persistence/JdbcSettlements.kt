package finance.titles.adapters.persistence

import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.stored
import finance.titles.api.TitleId
import finance.titles.application.SettlementRepository
import finance.titles.domain.PaymentMethod
import finance.titles.domain.Settlement
import finance.titles.domain.SettlementAmounts
import finance.titles.domain.SettlementDraft
import finance.titles.domain.SettlementReversal
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.MovementId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.LocalDate
import java.util.UUID

/** As liquidações e os estornos, que só aceitam inclusão. */
@Repository
class JdbcSettlements(private val db: JdbcTemplate) : SettlementRepository {
    override fun of(company: CompanyId, title: TitleId): List<Settlement> = db.query(
        "$SETTLEMENTS where s.company_id=? and s.title_id=? order by s.settled_on,s.recorded_at,s.id",
        SETTLEMENT,
        company.value,
        title.value,
    )

    override fun find(company: CompanyId, title: TitleId, id: MovementId): Settlement? =
        one("s.company_id=? and s.title_id=? and s.id=?", company, title.value, id.value)

    override fun settledBy(company: CompanyId, request: UUID): Settlement? = one("s.company_id=? and s.request_id=?", company, request)

    override fun reversedBy(company: CompanyId, request: UUID): Settlement? = one("r.company_id=? and r.request_id=?", company, request)

    private fun one(condition: String, company: CompanyId, vararg ids: UUID) =
        db.query("$SETTLEMENTS where $condition", SETTLEMENT, company.value, *ids).firstOrNull()

    override fun create(company: CompanyId, settlement: Settlement, request: UUID) {
        val (day, amounts, account, method) = settlement.draft
        db.update(
            """insert into title_settlement(company_id,id,title_id,settled_on,principal,interest,fine,discount,account_id,method,request_id)
                values(?,?,?,?,?,?,?,?,?,?,?)""",
            company.value,
            settlement.id.value,
            settlement.title.value,
            day,
            amounts.principal.amount,
            amounts.interest.amount,
            amounts.fine.amount,
            amounts.discount.amount,
            account.value,
            method.key,
            request,
        )
    }

    override fun reverse(company: CompanyId, settlement: MovementId, id: MovementId, reversal: SettlementReversal, request: UUID) {
        db.update(
            "insert into title_settlement_reversal(company_id,id,settlement_id,reversed_on,reason,request_id) values(?,?,?,?,?,?)",
            company.value,
            id.value,
            settlement.value,
            reversal.date,
            reversal.reason,
            request,
        )
    }
}

private const val SETTLEMENTS =
    """select s.id,s.title_id,s.settled_on,s.principal,s.interest,s.fine,s.discount,s.account_id,s.method,r.reversed_on,r.reason
        from title_settlement s
        left join title_settlement_reversal r on r.company_id=s.company_id and r.settlement_id=s.id"""

private val SETTLEMENT = RowMapper { row, _ ->
    val id = row.getObject("id", UUID::class.java)
    rehydrated(id) {
        Settlement(
            MovementId(id),
            TitleId(row.getObject("title_id", UUID::class.java)),
            SettlementDraft.stored(
                row.getObject("settled_on", LocalDate::class.java),
                SettlementAmounts.stored(row.money("principal"), row.money("interest"), row.money("fine"), row.money("discount")),
                FinancialAccountId(row.getObject("account_id", UUID::class.java)),
                stored<PaymentMethod>(row.getString("method")),
            ),
            row.getObject("reversed_on", LocalDate::class.java)?.let { SettlementReversal(it, row.getString("reason")) },
        )
    }
}

private fun ResultSet.money(column: String) = Money.of(getBigDecimal(column))

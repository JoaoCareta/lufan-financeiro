package finance.titles.adapters.persistence

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.stored
import finance.titles.api.AccruedAmount
import finance.titles.api.OutstandingAmount
import finance.titles.api.ReceivedAmount
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind
import finance.titles.application.ReadingRepository
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** As somas dos relatórios. O banco soma por mês, dia, conta e parceiro; o resultado de um período é conta de quem o monta. */
@Repository
class JdbcReadings(private val db: JdbcTemplate) : ReadingRepository {
    override fun accrued(company: CompanyId, from: YearMonth, until: YearMonth): List<AccruedAmount> = db.query(
        """select competence,kind,account_id,sum(amount) from title
            where company_id=? and competence>=? and competence<=? and cancellation_reason is null
            group by competence,kind,account_id order by competence,kind,account_id""",
        { row, _ -> AccruedAmount(row.month(1), stored(row.getString(2)), row.account(3), row.money(4)) },
        company.value,
        from.atDay(1),
        until.atDay(1),
    )

    override fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount> = db.query(
        """select last_day(e.day) as month,t.kind,t.account_id,sum(e.principal),sum(e.interest),sum(e.fine),sum(e.discount)
            from ($SETTLED) e join title t on t.company_id=? and t.id=e.title_id
            group by month,t.kind,t.account_id order by month,t.kind,t.account_id""",
        { row, _ ->
            val kind = stored<TitleKind>(row.getString(2))
            SettledAmount(row.month(1), kind, row.account(3), row.money(4), row.money(5), row.money(6), row.money(7))
        },
        *settledBetween(company, from, until),
        company.value,
    )

    override fun received(company: CompanyId, month: YearMonth, limit: Int): List<ReceivedAmount> = db.query(
        """select t.party_id,sum(e.principal+e.interest+e.fine-e.discount) as received
            from ($SETTLED) e join title t on t.company_id=? and t.id=e.title_id
            where t.kind=? group by t.party_id order by received desc,t.party_id limit ?""",
        { row, _ -> ReceivedAmount(PartyId(row.getObject(1, UUID::class.java)), row.money(2)) },
        *settledBetween(company, month, month),
        company.value,
        TitleKind.RECEIVABLE.key,
        limit,
    )

    override fun outstanding(company: CompanyId, until: LocalDate): List<OutstandingAmount> = db.query(
        """select due_date,kind,sum(balance) from title
            where company_id=? and due_date<=? and cancellation_reason is null and balance>0
            group by due_date,kind order by due_date,kind""",
        { row, _ -> OutstandingAmount(row.getObject(1, LocalDate::class.java), stored(row.getString(2)), row.money(3)) },
        company.value,
        until,
    )

    /** Os argumentos de [SETTLED]. */
    private fun settledBetween(company: CompanyId, from: YearMonth, until: YearMonth): Array<Any> {
        val period = listOf(company.value, from.atDay(1), until.atEndOfMonth())
        return (period + period).toTypedArray()
    }
}

/** As liquidações do período e, com o sinal trocado, os estornos dele, cada um pela própria data. */
private const val SETTLED =
    """select s.title_id,s.settled_on as day,s.principal,s.interest,s.fine,s.discount from title_settlement s
        where s.company_id=? and s.settled_on>=? and s.settled_on<=?
        union all select s.title_id,r.reversed_on,-s.principal,-s.interest,-s.fine,-s.discount from title_settlement_reversal r
        join title_settlement s on s.company_id=r.company_id and s.id=r.settlement_id
        where r.company_id=? and r.reversed_on>=? and r.reversed_on<=?"""

private fun ResultSet.month(column: Int) = YearMonth.from(getObject(column, LocalDate::class.java))

private fun ResultSet.account(column: Int) = ChartAccountId(getObject(column, UUID::class.java))

private fun ResultSet.money(column: Int) = Money.of(getBigDecimal(column))

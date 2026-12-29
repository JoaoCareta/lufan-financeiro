package finance.treasury.adapters.persistence

import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.treasury.api.DailyCash
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.MovementId
import finance.treasury.application.CashRepository
import finance.treasury.domain.Movement
import finance.treasury.domain.Position
import finance.treasury.domain.StatementEntry
import finance.treasury.domain.Transfer
import finance.treasury.domain.TransferDraft
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * As leituras do extrato vão todas pelo `ix_cash_movement_statement`, que também dá os saldos de hoje sem abrir a linha. O
 * `ix_cash_movement_daily` dá a soma por dia, também sem abrir a linha, e serve os saldos de um dia antigo. A posição se compara coluna
 * a coluna.
 */
@Repository
class JdbcCash(private val db: JdbcTemplate) : CashRepository {
    override fun sum(company: CompanyId, account: FinancialAccountId, until: Position): Money = Money.of(
        db.one(
            """select coalesce(sum(amount),0) from cash_movement
                where company_id=? and account_id=? and occurred_on<=? and (occurred_on<? or entry_number<=?)""",
            BigDecimal::class.java,
            company.value,
            account.value,
            until.date,
            until.date,
            until.entry,
        ),
    )

    override fun sums(company: CompanyId, until: LocalDate): Map<FinancialAccountId, Money> = db.query(
        "select account_id,sum(amount) from cash_movement where company_id=? and occurred_on<=? group by account_id",
        { row, _ -> FinancialAccountId(row.getObject(1, UUID::class.java)) to Money.of(row.getBigDecimal(2)) },
        company.value,
        until,
    ).toMap()

    override fun daily(company: CompanyId, from: LocalDate, until: LocalDate): List<DailyCash> = db.query(
        """select occurred_on,sum(greatest(amount,0)),sum(greatest(-amount,0)) from cash_movement
            where company_id=? and occurred_on>=? and occurred_on<=? and transfer_id is null
            group by occurred_on order by occurred_on""",
        { row, _ -> DailyCash(row.getObject(1, LocalDate::class.java), Money.of(row.getBigDecimal(2)), Money.of(row.getBigDecimal(3))) },
        company.value,
        from,
        until,
    )

    override fun firstMovement(company: CompanyId, account: FinancialAccountId): LocalDate? = db.query(
        "select occurred_on from cash_movement where company_id=? and account_id=? order by occurred_on,entry_number limit 1",
        { row, _ -> row.getObject(1, LocalDate::class.java) },
        company.value,
        account.value,
    ).firstOrNull()

    override fun page(company: CompanyId, account: FinancialAccountId, after: Position, until: LocalDate): Page<StatementEntry> {
        val rows = db.query(
            """$MOVEMENTS and m.account_id=? and m.occurred_on>=? and m.occurred_on<=? and (m.occurred_on>? or m.entry_number>?)
                order by m.occurred_on,m.entry_number limit ?""",
            MOVEMENT,
            company.value,
            account.value,
            after.date,
            until,
            after.date,
            after.entry,
            Page.SIZE + 1,
        )
        return Page.of(rows) { it.position.key }
    }

    override fun movement(company: CompanyId, id: MovementId): StatementEntry? =
        db.query("$MOVEMENTS and m.id=?", MOVEMENT, company.value, id.value).firstOrNull()

    override fun movementsOf(company: CompanyId, transfer: UUID): List<Movement> =
        db.query("$MOVEMENTS and m.transfer_id=? order by m.entry_number", MOVEMENT, company.value, transfer).map { it.movement }

    override fun transfer(company: CompanyId, id: UUID): Transfer? =
        db.query("$TRANSFERS and id=?", TRANSFER, company.value, id).firstOrNull()

    override fun transferredBy(company: CompanyId, request: UUID): Transfer? =
        db.query("$TRANSFERS and request_id=?", TRANSFER, company.value, request).firstOrNull()

    override fun reversed(company: CompanyId, transfer: UUID): Boolean =
        db.query("$TRANSFERS and reverses_id=?", TRANSFER, company.value, transfer).isNotEmpty()

    override fun create(company: CompanyId, transfer: Transfer, request: UUID) {
        val draft = transfer.draft
        db.update(
            """insert into treasury_transfer(company_id,id,from_account_id,to_account_id,occurred_on,amount,description,reverses_id,request_id)
                values(?,?,?,?,?,?,?,?,?)""",
            company.value,
            transfer.id,
            draft.from.value,
            draft.to.value,
            draft.date,
            draft.amount.amount,
            draft.description,
            transfer.reverses,
            request,
        )
    }

    override fun create(company: CompanyId, movements: List<Movement>) {
        db.batchUpdate(
            """insert into cash_movement(company_id,id,account_id,occurred_on,amount,description,transfer_id,reverses_id)
                values(?,?,?,?,?,?,?,?)""",
            movements.map {
                arrayOf<Any?>(
                    company.value,
                    it.id.value,
                    it.account.value,
                    it.date,
                    it.signed.amount,
                    it.description,
                    it.transfer,
                    it.reverses?.value,
                )
            },
        )
    }
}

/** O lançamento com o estorno dele (`r`), que é no máximo um. */
private const val MOVEMENTS =
    """select m.id,m.entry_number,m.account_id,m.occurred_on,m.amount,m.description,m.transfer_id,m.reverses_id,r.id as reversed_by
        from cash_movement m left join cash_movement r on r.company_id=m.company_id and r.reverses_id=m.id where m.company_id=?"""

private const val TRANSFERS =
    """select id,from_account_id,to_account_id,occurred_on,amount,description,reverses_id from treasury_transfer where company_id=?"""

private val MOVEMENT = RowMapper { row, _ ->
    val id = row.getObject("id", UUID::class.java)
    rehydrated(id) {
        StatementEntry(
            Movement.stored(
                MovementId(id),
                FinancialAccountId(row.getObject("account_id", UUID::class.java)),
                row.getObject("occurred_on", LocalDate::class.java),
                Money.of(row.getBigDecimal("amount")),
                row.getString("description"),
                row.getObject("transfer_id", UUID::class.java),
                row.getObject("reverses_id", UUID::class.java)?.let(::MovementId),
            ),
            row.getLong("entry_number"),
            row.getObject("reversed_by", UUID::class.java)?.let(::MovementId),
        )
    }
}

private val TRANSFER = RowMapper { row, _ ->
    val id = row.getObject(1, UUID::class.java)
    rehydrated(id) {
        Transfer.stored(
            id,
            TransferDraft.of(
                FinancialAccountId(row.getObject(2, UUID::class.java)),
                FinancialAccountId(row.getObject(3, UUID::class.java)),
                row.getObject(4, LocalDate::class.java),
                Money.of(row.getBigDecimal(5)),
                row.getString(6),
            ),
            row.getObject(7, UUID::class.java),
        )
    }
}

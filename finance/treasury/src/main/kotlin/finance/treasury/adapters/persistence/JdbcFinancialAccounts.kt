package finance.treasury.adapters.persistence

import finance.shared.adapters.persistence.ALPHABETICAL
import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.stored
import finance.treasury.api.FinancialAccountId
import finance.treasury.application.AccountRepository
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountName
import finance.treasury.domain.BankDetails
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Opening
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
class JdbcFinancialAccounts(private val db: JdbcTemplate) : AccountRepository {
    override fun all(company: CompanyId): List<FinancialAccount> =
        db.query("$FINANCIAL_ACCOUNTS order by name $ALPHABETICAL,id", FINANCIAL_ACCOUNT, company.value)

    override fun find(company: CompanyId, id: FinancialAccountId): FinancialAccount? =
        db.query("$FINANCIAL_ACCOUNTS and id=?", FINANCIAL_ACCOUNT, company.value, id.value).firstOrNull()

    override fun createdBy(company: CompanyId, request: UUID): FinancialAccount? =
        db.query("$FINANCIAL_ACCOUNTS and request_id=?", FINANCIAL_ACCOUNT, company.value, request).firstOrNull()

    override fun create(company: CompanyId, account: FinancialAccount, request: UUID) {
        val (name, bank) = account.details
        db.update(
            """insert into financial_account(company_id,id,name,kind,bank,branch,account_number,opened_on,opening,active,revision,request_id)
                values(?,?,?,?,?,?,?,?,?,?,?,?)""",
            company.value,
            account.id.value,
            name.text,
            account.details.kind.key,
            bank?.bank,
            bank?.branch,
            bank?.number,
            account.opening.date,
            account.opening.amount.amount,
            account.active,
            account.revision,
            request,
        )
    }

    override fun update(company: CompanyId, account: FinancialAccount) {
        val (name, bank) = account.details
        db.update(
            """update financial_account set name=?,kind=?,bank=?,branch=?,account_number=?,opened_on=?,opening=?,active=?,revision=?
                where company_id=? and id=?""",
            name.text,
            account.details.kind.key,
            bank?.bank,
            bank?.branch,
            bank?.number,
            account.opening.date,
            account.opening.amount.amount,
            account.active,
            account.revision,
            company.value,
            account.id.value,
        )
    }
}

private const val FINANCIAL_ACCOUNTS =
    "select id,name,kind,bank,branch,account_number,opened_on,opening,active,revision from financial_account where company_id=?"

private val FINANCIAL_ACCOUNT = RowMapper { row, _ ->
    val id = row.getObject("id", UUID::class.java)
    rehydrated(id) {
        FinancialAccount.stored(
            FinancialAccountId(id),
            AccountDetails(
                AccountName.of(row.getString("name")),
                BankDetails.of(
                    stored(row.getString("kind")),
                    row.getString("bank"),
                    row.getString("branch"),
                    row.getString("account_number"),
                ),
            ),
            Opening.stored(row.getObject("opened_on", LocalDate::class.java), Money.of(row.getBigDecimal("opening"))),
            row.getBoolean("active"),
            row.getInt("revision"),
        )
    }
}

package finance

import finance.access.api.Authorizer
import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.treasury.api.FinancialAccountId
import finance.treasury.application.AccountRepository
import finance.treasury.application.CashRepository
import finance.treasury.application.StatementSearch
import finance.treasury.application.TreasuryQuery
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Position
import finance.treasury.domain.StatementEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.config.AutowireCapableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import java.time.LocalDate
import java.util.UUID

/**
 * As leituras de uma consulta são do mesmo instante, também quando outro comando grava no meio delas. Roda sem transação de teste: a que
 * vale é a da consulta, com a anotação dela.
 */
@SpringBootTest
class TreasurySnapshotTest @Autowired constructor(
    private val db: JdbcTemplate,
    private val beans: AutowireCapableBeanFactory,
    private val authorizer: Authorizer,
    private val calendar: CompanyDirectory,
    private val accounts: AccountRepository,
    private val cash: CashRepository,
) {
    private val company = "instante-${UUID.randomUUID()}"
    private val person = Demo.actor(db.createAccount())

    init {
        db.createCompany(company)
        db.join(company, UUID.fromString(person.subject), Permission.TREASURY_OPEN, Permission.TREASURY_BALANCES)
    }

    /** O que outro comando grava, por outra conexão. */
    private fun move(account: UUID, amount: String) {
        schemaOwner().update(
            "insert into cash_movement(company_id,id,account_id,occurred_on,amount,description) values(?,?,?,'2026-01-20',?,'Venda')",
            company,
            UUID.randomUUID(),
            account,
            amount,
        )
    }

    /** A consulta de verdade, com a transação dela, que chama [between] logo depois de ler as contas ou a página do extrato. */
    private fun query(between: () -> Unit): TreasuryQuery {
        val interruptedAccounts = object : AccountRepository by accounts {
            override fun all(company: CompanyId): List<FinancialAccount> = accounts.all(company).also { between() }
        }
        val interruptedCash = object : CashRepository by cash {
            override fun page(company: CompanyId, account: FinancialAccountId, after: Position, until: LocalDate): Page<StatementEntry> =
                cash.page(company, account, after, until).also { between() }
        }
        val query = TreasuryQuery(authorizer, calendar, interruptedAccounts, interruptedCash)
        return beans.applyBeanPostProcessorsAfterInitialization(query, "treasuryQuery") as TreasuryQuery
    }

    @Test fun theStatementClosesOnItsLastLine() {
        val account = db.openFinancialAccount(company, "Caixa", "100.00")
        move(account, "10.00")
        val access = authorizer.require(person, Permission.TREASURY_BALANCES, CompanyId(company))
        val january = StatementSearch(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), null)
        val read = query { move(account, "5.00") }.statement(access, FinancialAccountId(account), january)
        assertEquals(listOf("110.00"), read.items.map { it.balance.toString() })
        assertEquals("110.00", read.closing.toString())
    }

    @Test fun theTotalIsOfTheListedAccounts() {
        val bank = db.openFinancialAccount(company, "Banco", "100.00")
        val read = query {
            move(bank, "-30.00")
            move(schemaOwner().openFinancialAccount(company, "Caixa"), "30.00")
        }.accounts(person, CompanyId(company))
        assertEquals(listOf("100.00"), read.items.map { it.balance.toString() })
        assertEquals("100.00", read.total.toString())
    }
}

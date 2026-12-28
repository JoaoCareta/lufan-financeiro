package finance

import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Page
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.application.TitleNames
import finance.titles.application.TitleQuery
import finance.titles.application.TitleRecords
import finance.titles.application.TitleRepository
import finance.titles.domain.DuePeriod
import finance.titles.domain.Title
import finance.titles.domain.TitleFilter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.config.AutowireCapableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

/**
 * As leituras de uma consulta são do mesmo instante, também quando outro comando grava no meio delas. Roda sem transação de teste: a que
 * vale é a da consulta, com a anotação dela.
 */
@SpringBootTest
class TitleSnapshotTest @Autowired constructor(
    private val db: JdbcTemplate,
    private val beans: AutowireCapableBeanFactory,
    private val calendar: CompanyDirectory,
    private val titles: TitleRepository,
    private val names: TitleNames,
    private val records: TitleRecords,
) {
    private val company = "instante-${UUID.randomUUID()}"
    private val access = CompanyAccess(CompanyId(company), GroupId(Demo.GROUP), Demo.actor(Demo.reader))
    private val account by lazy { db.addChartAccount(company, "expense", "Aluguel") }

    init {
        db.createCompany(company)
    }

    /** Um título de 100,00 gravado por outra conexão. */
    private fun issue(): UUID {
        val id = UUID.randomUUID()
        schemaOwner().update(
            """insert into title(company_id,id,plan_id,installment,installments,kind,account_id,description,competence,due_date,amount,
                balance,revision) values(?,?,?,1,1,'payable',?,'Aluguel','2027-01-01','2027-01-31',100,100,1)""",
            company,
            id,
            id,
            account,
        )
        return id
    }

    /** A consulta de verdade, com a transação dela, que chama [between] logo depois de ler a página ou o título. */
    private fun query(between: () -> Unit): TitleQuery {
        val interrupted = object : TitleRepository by titles {
            override fun page(company: CompanyId, kind: TitleKind, filter: TitleFilter, cursor: String?): Page<Title> =
                titles.page(company, kind, filter, cursor).also { between() }

            override fun find(company: CompanyId, kind: TitleKind, id: TitleId): Title? = titles.find(company, kind, id).also { between() }
        }
        return beans.applyBeanPostProcessorsAfterInitialization(
            TitleQuery(calendar, interrupted, names, records),
            "titleQuery",
        ) as TitleQuery
    }

    @Test fun theTotalsAreOfTheListedTitles() {
        issue()
        val everything = DuePeriod.of(null, null)
        val read = query { issue() }
            .page(access, TitleKind.PAYABLE, { TitleFilter.of(null, null, null, everything, null, null, it) }, after = null)
        assertEquals(listOf(1, 1, "100.00"), listOf(read.items.size, read.totals.count, read.totals.amount.toString()))
    }

    /** O saldo da ficha e as liquidações dela são do mesmo instante: a que entrou no meio não aparece com o saldo de antes. */
    @Test fun theRecordAgreesWithItsSettlements() {
        val id = issue()
        val bank = db.openFinancialAccount(company, "Banco")
        val movement = UUID.randomUUID()
        val read = query {
            val other = schemaOwner()
            other.update(
                """insert into cash_movement(company_id,id,account_id,occurred_on,amount,description)
                    values(?,?,?,'2026-01-20',-60,'Aluguel')""",
                company,
                movement,
                bank,
            )
            other.update(
                """insert into title_settlement(company_id,id,title_id,settled_on,principal,interest,fine,discount,account_id,method,request_id)
                    values(?,?,?,'2026-01-20',60,0,0,0,?,'pix',?)""",
                company,
                movement,
                id,
                bank,
                movement,
            )
            other.update("update title set balance=40 where company_id=? and id=?", company, id)
        }.title(access, TitleKind.PAYABLE, TitleId(id))
        assertEquals("100.00" to 0, read.title.balance.toString() to read.settlements.size)
    }

    @Test fun theRecordAgreesWithItsInstallments() {
        val id = issue()
        val read = query { schemaOwner().update("update title set balance=40 where company_id=? and id=?", company, id) }
            .title(access, TitleKind.PAYABLE, TitleId(id))
        assertEquals(listOf("100.00", "100.00"), (listOf(read.title.balance) + read.installments.map { it.balance }).map { it.toString() })
    }
}

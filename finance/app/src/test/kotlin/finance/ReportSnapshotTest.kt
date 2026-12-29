package finance

import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.chart.api.ChartAccounts
import finance.reports.application.ReportQuery
import finance.reports.domain.Regime
import finance.reports.domain.ReportPeriod
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind.RECEIVABLE
import finance.titles.api.TitleReadings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.config.AutowireCapableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.YearMonth
import java.util.UUID

/**
 * As leituras de um relatório são do mesmo instante, também quando outro comando grava no meio delas. Roda sem transação de teste: a que
 * vale é a da consulta, com a anotação dela. As portas só exigem uma transação, e aceitariam uma que lê o que acabou de ser gravado.
 */
@SpringBootTest
class ReportSnapshotTest @Autowired constructor(
    private val db: JdbcTemplate,
    private val beans: AutowireCapableBeanFactory,
    private val calendar: CompanyDirectory,
    private val titles: TitleReadings,
    private val charts: ChartAccounts,
) {
    private val company = CompanyId("instante-${UUID.randomUUID()}")
    private val november = YearMonth.of(2026, 11)

    @Test fun theIncomeStatementIsOfOneInstant() {
        val elsewhere = Bookkeeping(schemaOwner(), company)
        val sales = elsewhere.chartAccount(RECEIVABLE, "Vendas")
        val customer = elsewhere.party("Ana")
        fun issue() = elsewhere.title(RECEIVABLE, customer, sales, "2026-11", "2026-11-30", "100.00")
        issue()
        val readOnly = mutableListOf<Boolean>()
        val interrupted = object : TitleReadings by titles {
            override fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount> =
                titles.settled(company, from, until).also {
                    readOnly += TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                    issue()
                }
        }
        val query = beans.applyBeanPostProcessorsAfterInitialization(
            ReportQuery(calendar, interrupted, charts),
            "reportQuery",
        ) as ReportQuery
        val access = CompanyAccess(company, GroupId(Demo.GROUP), Demo.actor(Demo.reader))
        fun total() = query.incomeStatement(access, Regime.ACCRUAL) { ReportPeriod.of(november, november, it) }.total.toString()
        assertEquals(listOf("100.00", "200.00"), listOf(total(), total()))
        assertEquals(listOf(true, true), readOnly)
    }
}

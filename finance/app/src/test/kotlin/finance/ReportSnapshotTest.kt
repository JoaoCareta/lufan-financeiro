package finance

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.access.api.RecordScope
import finance.chart.api.ChartAccounts
import finance.parties.api.Parties
import finance.reports.application.ReportQuery
import finance.reports.domain.CashPeriod
import finance.reports.domain.DashboardMonth
import finance.reports.domain.Regime
import finance.reports.domain.ReportPeriod
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Money
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind.RECEIVABLE
import finance.titles.api.TitleReadings
import finance.treasury.api.AccountBalance
import finance.treasury.api.CashReadings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.config.AutowireCapableBeanFactory
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.LocalDate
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
    private val cash: CashReadings,
    private val charts: ChartAccounts,
    private val parties: Parties,
    private val authorizer: Authorizer,
) {
    private val company = CompanyId("instante-${UUID.randomUUID()}")
    private val november = YearMonth.of(2026, 11)

    @Test fun theIncomeStatementIsOfOneInstant() {
        val totals = interrupted { query, access ->
            query.incomeStatement(access, Regime.ACCRUAL) { ReportPeriod.of(november, november, it) }.total
        }
        assertEquals(listOf("100.00", "200.00"), totals)
    }

    @Test fun theCashFlowIsOfOneInstant() {
        val totals = interrupted { query, access -> query.cashFlow(access) { CashPeriod.of(it, it, it) }.closing }
        assertEquals(listOf("100.00", "200.00"), totals)
    }

    /** Sem os blocos dos outros módulos: o título novo entra depois das liquidações e antes dos títulos em aberto. */
    @Test fun theDashboardIsOfOneInstant() {
        val totals = interrupted { query, access -> query.dashboard(access) { DashboardMonth.of(null, it) }.receivable }
        assertEquals(listOf("100.00", "200.00"), totals)
    }

    /**
     * O número de dois relatórios seguidos, numa empresa com um título de 100,00 que vence hoje. Outro título igual entra logo depois da
     * primeira leitura de cada relatório, por outra conexão: só o relatório seguinte pode contá-lo.
     */
    private fun interrupted(total: (ReportQuery, CompanyAccess) -> Money): List<String> {
        val elsewhere = Bookkeeping(schemaOwner(), company)
        val sales = elsewhere.chartAccount(RECEIVABLE, "Vendas")
        val customer = elsewhere.party("Ana")
        val due = calendar.today(company).toString()
        val readOnly = mutableListOf<Boolean>()
        fun issue() = elsewhere.title(RECEIVABLE, customer, sales, "2026-11", due, "100.00")
        fun interrupt() {
            readOnly += TransactionSynchronizationManager.isCurrentTransactionReadOnly()
            issue()
        }
        issue()
        val interruptedTitles = object : TitleReadings by titles {
            override fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount> =
                titles.settled(company, from, until).also { interrupt() }
        }
        val interruptedCash = object : CashReadings by cash {
            override fun balances(company: CompanyId, on: LocalDate): List<AccountBalance> = cash.balances(company, on).also { interrupt() }
        }
        val onlyReports = object : Authorizer by authorizer {
            override fun availableScope(actor: Actor, action: Permission, company: CompanyId) =
                RecordScope(GroupId(Demo.GROUP), granted = false) { false }
        }
        val query = beans.applyBeanPostProcessorsAfterInitialization(
            ReportQuery(calendar, interruptedTitles, interruptedCash, charts, parties, onlyReports),
            "reportQuery",
        ) as ReportQuery
        val access = CompanyAccess(company, GroupId(Demo.GROUP), Demo.actor(Demo.reader))
        val totals = List(2) { total(query, access).toString() }
        assertEquals(listOf(true, true), readOnly)
        return totals
    }
}

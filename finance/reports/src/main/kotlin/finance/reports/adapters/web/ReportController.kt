package finance.reports.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.reports.application.ReportQuery
import finance.reports.domain.CashFlow
import finance.reports.domain.CashPeriod
import finance.reports.domain.Dashboard
import finance.reports.domain.DashboardMonth
import finance.reports.domain.IncomeStatement
import finance.reports.domain.Regime
import finance.reports.domain.ReportPeriod
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.format.annotation.DateTimeFormat.ISO
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.time.YearMonth

/** Os relatórios da empresa. Só consultam, e cada resposta diz o regime em que conta. */
@RestController
@RequestMapping("/api/companies/{company}/reports")
@CompanyRoutes(CompanyModule.REPORTS)
class ReportController(private val query: ReportQuery) {
    @RequiresAction(Permission.REPORTS_OPEN)
    @GetMapping("/income-statement")
    fun incomeStatement(
        access: CompanyAccess,
        @RequestParam regime: String?,
        @RequestParam from: YearMonth?,
        @RequestParam until: YearMonth?,
    ): IncomeStatement = query.incomeStatement(access, Regime.of(regime)) { today -> ReportPeriod.of(from, until, today) }

    /** Todo número daqui é saldo, ou leva a um: sem a permissão dos saldos, não há o que mostrar. */
    @RequiresAction(Permission.REPORTS_OPEN, Permission.TREASURY_BALANCES)
    @GetMapping("/cash-flow")
    fun cashFlow(
        access: CompanyAccess,
        @RequestParam @DateTimeFormat(iso = ISO.DATE) from: LocalDate?,
        @RequestParam @DateTimeFormat(iso = ISO.DATE) until: LocalDate?,
    ): CashFlow = query.cashFlow(access) { today -> CashPeriod.of(from, until, today) }

    /** Quem não vê os saldos ou não consulta os parceiros recebe o painel sem o bloco deles. */
    @RequiresAction(Permission.REPORTS_OPEN)
    @GetMapping("/dashboard")
    fun dashboard(access: CompanyAccess, @RequestParam month: YearMonth?): Dashboard =
        query.dashboard(access) { today -> DashboardMonth.of(month, today) }
}

package finance.reports.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.reports.application.ReportQuery
import finance.reports.domain.IncomeStatement
import finance.reports.domain.Regime
import finance.reports.domain.ReportPeriod
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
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
}

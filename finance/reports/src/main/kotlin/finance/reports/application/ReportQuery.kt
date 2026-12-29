package finance.reports.application

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.chart.api.ChartAccounts
import finance.parties.api.Parties
import finance.reports.domain.AccountAmount
import finance.reports.domain.CashFlow
import finance.reports.domain.CashPeriod
import finance.reports.domain.CustomerAmount
import finance.reports.domain.Dashboard
import finance.reports.domain.DashboardMonth
import finance.reports.domain.IncomeStatement
import finance.reports.domain.Regime
import finance.reports.domain.ReportPeriod
import finance.shared.kernel.CompanyId
import finance.titles.api.TitleReadings
import finance.treasury.api.CashReadings
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.YearMonth

/** Quantos clientes o painel mostra: os que mais pagaram no mês. */
private const val LARGEST_CUSTOMERS = 8

/**
 * Os relatórios para a tela, com a consulta já conferida na concessão ([CompanyAccess]). Cada um faz várias leituras, e com
 * `REPEATABLE_READ` elas são do mesmo instante: as portas entram nesta transação e não garantem isso sozinhas.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ReportQuery(
    private val calendar: CompanyDirectory,
    private val titles: TitleReadings,
    private val cash: CashReadings,
    private val charts: ChartAccounts,
    private val parties: Parties,
    private val authorizer: Authorizer,
) {
    /** O [period] chega como função do dia corrente da empresa, que decide o ano de quem não o diz. */
    fun incomeStatement(access: CompanyAccess, regime: Regime, period: (LocalDate) -> ReportPeriod): IncomeStatement {
        val company = access.company
        val asked = period(calendar.today(company))
        val settled = titles.settled(company, asked.from, asked.until)
        val amounts = when (regime) {
            Regime.ACCRUAL -> titles.accrued(company, asked.from, asked.until).map { AccountAmount(it.month, it.account, it.amount) }
            Regime.CASH -> settled.map { AccountAmount(it.month, it.account, it.principal) }
        }
        val accounts = charts.summaries(company, amounts.map { it.account }.toSet())
        return IncomeStatement.of(regime, asked.months, amounts, settled, accounts)
    }

    fun cashFlow(access: CompanyAccess, period: (LocalDate) -> CashPeriod): CashFlow {
        val company = access.company
        val asked = period(calendar.today(company))
        val realized = minOf(asked.until, asked.today)
        return CashFlow.of(
            asked,
            cash.balances(company, asked.base),
            cash.daily(company, asked.from, realized),
            cash.opened(company, asked.from, realized),
            titles.outstanding(company, asked.until),
        )
    }

    /** Os saldos e os nomes dos clientes são de outros módulos, e só vai o que a pessoa vê neles. O resto é de quem abre os relatórios. */
    fun dashboard(access: CompanyAccess, month: (LocalDate) -> DashboardMonth): Dashboard {
        val company = access.company
        val asked = month(calendar.today(company))
        val settled = titles.settled(company, asked.evolution.first(), asked.month)
        val accounts = charts.summaries(company, settled.filter { it.month == asked.month }.map { it.account }.toSet())
        val outstanding = titles.outstanding(company, asked.dueUntil)
        val treasury = authorizer.availableScope(access.actor, Permission.TREASURY_OPEN, company)
        val balances = if (treasury.allowsField(Permission.TREASURY_BALANCES)) cash.balances(company, asked.today) else null
        val names = authorizer.availableScope(access.actor, Permission.PARTIES_OPEN, company).granted
        return Dashboard.of(asked, settled, accounts, outstanding, balances, if (names) customers(company, asked.month) else null)
    }

    private fun customers(company: CompanyId, month: YearMonth): List<CustomerAmount> {
        val received = titles.received(company, month, LARGEST_CUSTOMERS)
        val names = parties.summaries(company, received.map { it.party }.toSet())
        return received.map { CustomerAmount(names.getValue(it.party).name, it.amount) }
    }
}

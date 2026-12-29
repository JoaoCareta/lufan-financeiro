package finance.reports.domain

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.titles.api.OutstandingAmount
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind
import finance.treasury.api.AccountBalance
import java.time.YearMonth

private const val LARGEST_GROUPS = 6

/**
 * O painel de um mês. [receivable] e [payable] são o que vence em [month], e os vencidos, o que venceu antes de hoje, seja de que mês
 * for: o título do mês que já passou do dia está nos dois. [balances] são os de hoje.
 *
 * [balances] é nulo para quem não vê os saldos, e [customers], para quem não consulta os parceiros: a lista vazia é a de quem vê e não
 * tem nenhum.
 */
data class Dashboard(
    val regime: Regime,
    val month: YearMonth,
    val received: Money,
    val paid: Money,
    val result: Money,
    val receivable: Money,
    val payable: Money,
    val overdueReceivable: Money,
    val overduePayable: Money,
    val balances: AccountBalances?,
    val revenueByGroup: List<GroupAmount>,
    val expenseByGroup: List<GroupAmount>,
    val customers: List<CustomerAmount>?,
    val evolution: List<MonthResult>,
) {
    companion object {
        /**
         * [settled] cobre os meses de [DashboardMonth.evolution], e [outstanding], os vencimentos até [DashboardMonth.dueUntil]. Só as
         * contas liquidadas no mês precisam estar em [accounts].
         */
        fun of(
            asked: DashboardMonth,
            settled: List<SettledAmount>,
            accounts: Map<ChartAccountId, ChartAccountSummary>,
            outstanding: List<OutstandingAmount>,
            balances: List<AccountBalance>?,
            customers: List<CustomerAmount>?,
        ): Dashboard {
            val evolution = asked.evolution.map { month -> MonthResult.of(month, settled.filter { it.month == month }) }
            val current = evolution.last()
            val ofMonth = settled.filter { it.month == asked.month }
            val principal = ofMonth.map { AccountAmount(it.month, it.account, it.principal) }
            val statement = IncomeStatement.of(Regime.CASH, listOf(asked.month), principal, ofMonth, accounts)
            val due = outstanding.filter { YearMonth.from(it.dueDate) == asked.month }
            val overdue = outstanding.filter { it.isOverdue(asked.today) }
            return Dashboard(
                regime = Regime.CASH,
                month = asked.month,
                received = current.received,
                paid = current.paid,
                result = current.result,
                receivable = due.total(TitleKind.RECEIVABLE),
                payable = due.total(TitleKind.PAYABLE),
                overdueReceivable = overdue.total(TitleKind.RECEIVABLE),
                overduePayable = overdue.total(TitleKind.PAYABLE),
                balances = balances?.let { items -> AccountBalances(items, items.map { it.balance }.total()) },
                revenueByGroup = largest(statement.revenues.groups),
                expenseByGroup = largest(statement.expenses.groups),
                customers = customers?.sortedWith(compareByDescending<CustomerAmount> { it.amount }.thenBy { Text.key(it.name) }),
                evolution = evolution,
            )
        }

        /** Os [groups] chegam por nome, e a ordenação mantém essa ordem no empate. O que passa dos maiores vira uma linha só, no fim. */
        private fun largest(groups: List<StatementGroup>): List<GroupAmount> {
            val sorted = groups.sortedByDescending { it.total }.map { GroupAmount(it.name, it.total) }
            val rest = sorted.drop(LARGEST_GROUPS)
            return if (rest.isEmpty()) sorted else sorted.take(LARGEST_GROUPS) + GroupAmount(null, rest.map { it.amount }.total())
        }
    }
}

/** O saldo de cada conta, com as inativas, e o de todas. */
data class AccountBalances(val items: List<AccountBalance>, val total: Money)

/** O principal de um grupo do plano no mês. Sem [name], é a soma dos grupos que não couberam: nenhum grupo da empresa fica sem nome. */
data class GroupAmount(val name: String?, val amount: Money)

/** O que um cliente pagou no mês, menos os estornos. */
data class CustomerAmount(val name: String, val amount: Money)

/** O que passou pelo caixa num mês, dos títulos a receber e dos a pagar, já com juros, multas, descontos e estornos. */
data class MonthResult(val month: YearMonth, val received: Money, val paid: Money, val result: Money) {
    companion object {
        fun of(month: YearMonth, settled: List<SettledAmount>): MonthResult {
            fun moved(kind: TitleKind) = settled.filter { it.kind == kind }
                .map { it.principal + it.interest + it.fine - it.discount }.total()
            val (received, paid) = moved(TitleKind.RECEIVABLE) to moved(TitleKind.PAYABLE)
            return MonthResult(month, received, paid, received - paid)
        }
    }
}

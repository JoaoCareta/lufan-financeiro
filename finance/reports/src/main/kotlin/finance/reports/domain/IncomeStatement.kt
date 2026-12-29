package finance.reports.domain

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind
import java.time.YearMonth

/** O que uma conta do plano tem num mês, no regime do relatório: o valor dos títulos ou o principal liquidado. */
data class AccountAmount(val month: YearMonth, val account: ChartAccountId, val amount: Money)

/** O DRE: as receitas menos as despesas de cada mês de [months], no [regime] dito. Toda lista de valores segue a ordem dos meses. */
data class IncomeStatement(
    val regime: Regime,
    val months: List<YearMonth>,
    val revenues: StatementSection,
    val expenses: StatementSection,
    val result: List<Money>,
    val total: Money,
) {
    companion object {
        /**
         * As contas aparecem com o nome e o grupo que têm agora em [accounts], também as inativas. Os juros, as multas e os descontos
         * saem de [settled] nos dois regimes: o desconto que a empresa ganha ao pagar é receita, e o que ela dá ao receber, despesa.
         */
        fun of(
            regime: Regime,
            months: List<YearMonth>,
            amounts: List<AccountAmount>,
            settled: List<SettledAmount>,
            accounts: Map<ChartAccountId, ChartAccountSummary>,
        ): IncomeStatement {
            val lines = StatementLines(months, amounts.groupBy { accounts.getValue(it.account) }, settled)
            val revenues = lines.section(
                Nature.REVENUE,
                lines.financial("Juros e multas recebidos", TitleKind.RECEIVABLE) { it.interest + it.fine },
                lines.financial("Descontos obtidos", TitleKind.PAYABLE) { it.discount },
            )
            val expenses = lines.section(
                Nature.EXPENSE,
                lines.financial("Juros e multas pagos", TitleKind.PAYABLE) { it.interest + it.fine },
                lines.financial("Descontos concedidos", TitleKind.RECEIVABLE) { it.discount },
            )
            val result = revenues.totals.zip(expenses.totals, Money::minus)
            return IncomeStatement(regime, months, revenues, expenses, result, result.total())
        }
    }
}

/** As receitas ou as despesas: os grupos do plano e, à parte, os juros, as multas e os descontos ([financial]). */
data class StatementSection(
    val groups: List<StatementGroup>,
    val financial: List<StatementLine>,
    val totals: List<Money>,
    val total: Money,
)

data class StatementGroup(val name: String, val accounts: List<StatementLine>, val totals: List<Money>, val total: Money)

/** O [code] é o da conta do plano; a conta sem código e as linhas de juros, multas e descontos não o têm. */
data class StatementLine(val code: String?, val name: String, val amounts: List<Money>, val total: Money)

/** As linhas de um DRE. A conta que está em [accounts] tem linha, mesmo que some zero: ela teve lançamento no período. */
private class StatementLines(
    private val months: List<YearMonth>,
    private val accounts: Map<ChartAccountSummary, List<AccountAmount>>,
    private val settled: List<SettledAmount>,
) {
    /** A linha de juros, multas ou descontos que é zero em todos os meses não aparece: não houve nenhum. */
    fun section(nature: Nature, vararg financial: StatementLine): StatementSection {
        val groups = groups(nature)
        val shown = financial.filter { line -> line.amounts.any { it != Money.ZERO } }
        val totals = columns(groups.map { it.totals } + shown.map { it.amounts })
        return StatementSection(groups, shown, totals, totals.total())
    }

    fun financial(name: String, kind: TitleKind, amount: (SettledAmount) -> Money): StatementLine =
        line(null, name, settled.filter { it.kind == kind }.map { it.month to amount(it) })

    /** Os grupos por nome e, em cada um, as contas por código, com as sem código no fim, e nome, como no plano. */
    private fun groups(nature: Nature): List<StatementGroup> =
        accounts.keys.filter { it.nature == nature }.groupBy { it.groupName }.toList().sortedBy { (name) -> Text.key(name) }
            .map { (name, members) ->
                val lines = members.sortedWith(PLAN_ORDER).map { account ->
                    line(account.code, account.name, accounts.getValue(account).map { it.month to it.amount })
                }
                val totals = columns(lines.map { it.amounts })
                StatementGroup(name, lines, totals, totals.total())
            }

    private fun line(code: String?, name: String, facts: List<Pair<YearMonth, Money>>): StatementLine {
        val amounts = months.map { month -> facts.filter { it.first == month }.map { it.second }.total() }
        return StatementLine(code, name, amounts, amounts.total())
    }

    /** A soma das [rows], mês a mês. */
    private fun columns(rows: List<List<Money>>): List<Money> = months.indices.map { month -> rows.map { it[month] }.total() }
}

private val PLAN_ORDER = compareBy<ChartAccountSummary, String?>(nullsLast()) { it.code }.thenBy { Text.key(it.name) }

internal fun List<Money>.total(): Money = fold(Money.ZERO, Money::plus)

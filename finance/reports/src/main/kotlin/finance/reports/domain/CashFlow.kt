package finance.reports.domain

import finance.shared.kernel.Money
import finance.titles.api.OutstandingAmount
import finance.titles.api.TitleKind
import finance.treasury.api.AccountBalance
import finance.treasury.api.DailyCash
import finance.treasury.api.OpenedAccount
import java.time.LocalDate

/**
 * O dinheiro da empresa dia a dia: o que as contas já moveram e, de [today] em diante, o que os títulos em aberto preveem.
 *
 * [closing] é o saldo prudente: desconta o [overduePayable] e não conta com o [overdueReceivable], que não tem data para entrar.
 * [closingIfCollected] soma os dois. No período que só começa depois de hoje, o [overduePayable] já saiu do [opening].
 *
 * As linhas de hoje ainda não descontam o [overduePayable], que sai logo depois delas. Sem linha depois de hoje, a última de [days]
 * difere de [closing], e o saldo final é [closing].
 */
data class CashFlow(
    val regime: Regime,
    val today: LocalDate,
    val opening: Money,
    val overduePayable: Money,
    val days: List<CashFlowDay>,
    val closing: Money,
    val overdueReceivable: Money,
    val closingIfCollected: Money,
) {
    companion object {
        /**
         * As [balances] são as do dia [CashPeriod.base], [cash] e [opened] vão até hoje, e [outstanding] traz os saldos em aberto que
         * vencem até o fim do período, com os vencidos.
         */
        fun of(
            period: CashPeriod,
            balances: List<AccountBalance>,
            cash: List<DailyCash>,
            opened: List<OpenedAccount>,
            outstanding: List<OutstandingAmount>,
        ): CashFlow {
            val (overdue, due) = outstanding.filter { period.until >= period.today }.partition { it.isOverdue(period.today) }
            val (before, within) = due.partition { it.dueDate < period.from }
            val payable = overdue.total(TitleKind.PAYABLE)
            val deducted = if (period.from > period.today) payable else Money.ZERO
            val opening = balances.map { it.balance }.total() + before.total(TitleKind.RECEIVABLE) -
                before.total(TitleKind.PAYABLE) - deducted
            val rows = realized(cash, opened) + forecast(within)
            val moves = if (payable == deducted || rows.any { it.date == period.today }) rows else withToday(rows, period.today)
            val afterToday = payable - deducted
            val running = moves.runningFold(opening) { balance, move -> balance + move.opened + move.inflow - move.outflow }
            val days = moves.zip(running.drop(1)) { move, balance ->
                move.copy(balance = if (move.date > period.today) balance - afterToday else balance)
            }
            val closing = running.last() - afterToday
            val receivable = overdue.total(TitleKind.RECEIVABLE)
            return CashFlow(Regime.CASH, period.today, opening, payable, days, closing, receivable, closing + receivable)
        }

        private fun realized(cash: List<DailyCash>, opened: List<OpenedAccount>): List<CashFlowDay> {
            val moved = cash.associateBy { it.date }
            return (moved.keys + opened.map { it.date }).sorted().map { date ->
                val added = opened.filter { it.date == date }.map { it.amount }.total()
                CashFlowDay(date, false, added, moved[date]?.inflow ?: Money.ZERO, moved[date]?.outflow ?: Money.ZERO, Money.ZERO)
            }.filter { it.opened != Money.ZERO || it.inflow != Money.ZERO || it.outflow != Money.ZERO }
        }

        /** Hoje sem valor nenhum, no meio das [rows]: é depois dele que sai o vencido a pagar. */
        private fun withToday(rows: List<CashFlowDay>, today: LocalDate): List<CashFlowDay> =
            (rows + CashFlowDay(today, false, Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO)).sortedBy { it.date }

        private fun forecast(within: List<OutstandingAmount>): List<CashFlowDay> =
            within.groupBy { it.dueDate }.toSortedMap().map { (date, titles) ->
                CashFlowDay(date, true, Money.ZERO, titles.total(TitleKind.RECEIVABLE), titles.total(TitleKind.PAYABLE), Money.ZERO)
            }
    }
}

/**
 * Um dia com valor. [forecast]: os valores vêm dos títulos em aberto. [opened] é o saldo inicial das contas abertas nele, que não é
 * entrada, e [balance], o saldo depois da linha. Hoje pode ter duas linhas, a do realizado e a do previsto, nesta ordem.
 */
data class CashFlowDay(
    val date: LocalDate,
    val forecast: Boolean,
    val opened: Money,
    val inflow: Money,
    val outflow: Money,
    val balance: Money,
)

/** O que vence hoje ainda não venceu. */
internal fun OutstandingAmount.isOverdue(today: LocalDate): Boolean = dueDate < today

internal fun List<OutstandingAmount>.total(kind: TitleKind): Money = filter { it.kind == kind }.map { it.balance }.total()

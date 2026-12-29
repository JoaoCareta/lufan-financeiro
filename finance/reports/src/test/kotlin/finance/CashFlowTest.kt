package finance

import finance.reports.domain.CashFlow
import finance.reports.domain.CashPeriod
import finance.reports.domain.Regime
import finance.shared.kernel.Money
import finance.titles.api.OutstandingAmount
import finance.titles.api.TitleKind.PAYABLE
import finance.titles.api.TitleKind.RECEIVABLE
import finance.treasury.api.AccountBalance
import finance.treasury.api.DailyCash
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import finance.treasury.api.OpenedAccount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

private const val TODAY = "2026-12-15"

/** O fluxo a partir do que as portas publicam. Os números são os de `docs/qa/fase-2-exemplo.md`, seções 5, 6 e 7. */
@Tag("unit")
class CashFlowTest {
    private val opened = listOf(
        opening("2026-09-30", "10000.00"),
        opening("2026-09-30", "500.00"),
        opening("2026-11-16", "2000.00"),
    )
    private val cash = listOf(
        moved("2026-10-15", "400.00", "0"),
        moved("2026-10-20", "333.33", "0"),
        moved("2026-10-30", "0", "420.00"),
        moved("2026-11-05", "0", "1200.00"),
        moved("2026-11-10", "850.00", "0"),
        moved("2026-11-18", "0", "700.00"),
        moved("2026-11-20", "200.00", "0"),
        moved("2026-11-25", "0", "150.00"),
        moved("2026-12-01", "700.00", "0"),
        moved("2026-12-03", "0", "850.00"),
        moved("2026-12-05", "140.00", "0"),
        moved("2026-12-07", "0", "1236.00"),
        moved("2026-12-15", "1300.00", "0"),
    )
    private val outstanding = listOf(
        OutstandingAmount(day("2026-11-10"), RECEIVABLE, money("900.00")),
        OutstandingAmount(day("2026-11-30"), PAYABLE, money("450.00")),
        OutstandingAmount(day("2026-12-10"), PAYABLE, money("95.50")),
        OutstandingAmount(day("2026-12-15"), RECEIVABLE, money("500.00")),
        OutstandingAmount(day("2026-12-20"), RECEIVABLE, money("333.34")),
        OutstandingAmount(day("2026-12-22"), PAYABLE, money("180.00")),
        OutstandingAmount(day("2027-01-05"), PAYABLE, money("1200.00")),
        OutstandingAmount(day("2027-01-08"), RECEIVABLE, money("600.00")),
    )

    private fun day(text: String) = LocalDate.parse(text)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun opening(on: String, amount: String) = OpenedAccount(day(on), money(amount))

    private fun moved(on: String, inflow: String, outflow: String) = DailyCash(day(on), money(inflow), money(outflow))

    /** O fluxo com o que cada porta responderia ao período: o saldo no fim do dia de partida e os fatos até o limite pedido. */
    private fun flow(
        from: String,
        until: String,
        cash: List<DailyCash> = this.cash,
        opened: List<OpenedAccount> = this.opened,
        outstanding: List<OutstandingAmount> = this.outstanding,
    ): CashFlow {
        val period = CashPeriod.of(day(from), day(until), day(TODAY))
        val dates = period.from..minOf(period.until, period.today)
        val balances = opened.filter { it.date <= period.base }.map { balance(it.amount) } +
            cash.filter { it.date <= period.base }.map { balance(it.inflow - it.outflow) }
        return CashFlow.of(
            period,
            balances,
            cash.filter { it.date in dates },
            opened.filter { it.date in dates },
            outstanding.filter { it.dueDate <= period.until },
        )
    }

    private val account = FinancialAccountSummary(FinancialAccountId(UUID.randomUUID()), "Conta", true)

    private fun balance(amount: Money) = AccountBalance(account, amount)

    /** Uma linha como no exemplo: dia, tipo, conta nova, entradas, saídas e saldo. */
    private fun rows(flow: CashFlow) = flow.days.map {
        "${it.date} ${if (it.forecast) "previsto" else "realizado"} | ${it.opened} | ${it.inflow} | ${it.outflow} | ${it.balance}"
    }

    /** O saldo inicial, o final, os dois vencidos e o saldo se os atrasados pagarem. */
    private fun ends(flow: CashFlow) = with(flow) {
        listOf(opening, closing, overduePayable, overdueReceivable, closingIfCollected).joinToString(" ")
    }

    @Test fun aPeriodAcrossTodayIsTheExample() {
        val read = flow("2026-11-01", "2026-12-31")
        assertEquals(Regime.CASH to day(TODAY), read.regime to read.today)
        assertEquals(
            listOf(
                "2026-11-05 realizado | 0.00 | 0.00 | 1200.00 | 9613.33",
                "2026-11-10 realizado | 0.00 | 850.00 | 0.00 | 10463.33",
                "2026-11-16 realizado | 2000.00 | 0.00 | 0.00 | 12463.33",
                "2026-11-18 realizado | 0.00 | 0.00 | 700.00 | 11763.33",
                "2026-11-20 realizado | 0.00 | 200.00 | 0.00 | 11963.33",
                "2026-11-25 realizado | 0.00 | 0.00 | 150.00 | 11813.33",
                "2026-12-01 realizado | 0.00 | 700.00 | 0.00 | 12513.33",
                "2026-12-03 realizado | 0.00 | 0.00 | 850.00 | 11663.33",
                "2026-12-05 realizado | 0.00 | 140.00 | 0.00 | 11803.33",
                "2026-12-07 realizado | 0.00 | 0.00 | 1236.00 | 10567.33",
                "2026-12-15 realizado | 0.00 | 1300.00 | 0.00 | 11867.33",
                "2026-12-15 previsto | 0.00 | 500.00 | 0.00 | 12367.33",
                "2026-12-20 previsto | 0.00 | 333.34 | 0.00 | 12155.17",
                "2026-12-22 previsto | 0.00 | 0.00 | 180.00 | 11975.17",
            ),
            rows(read),
        )
        assertEquals("10813.33 11975.17 545.50 900.00 12875.17", ends(read))
    }

    @Test fun aPastPeriodIsTheExample() {
        val read = flow("2026-10-01", "2026-11-30")
        assertEquals(
            listOf(
                "2026-10-15 realizado | 0.00 | 400.00 | 0.00 | 10900.00",
                "2026-10-20 realizado | 0.00 | 333.33 | 0.00 | 11233.33",
                "2026-10-30 realizado | 0.00 | 0.00 | 420.00 | 10813.33",
                "2026-11-05 realizado | 0.00 | 0.00 | 1200.00 | 9613.33",
                "2026-11-10 realizado | 0.00 | 850.00 | 0.00 | 10463.33",
                "2026-11-16 realizado | 2000.00 | 0.00 | 0.00 | 12463.33",
                "2026-11-18 realizado | 0.00 | 0.00 | 700.00 | 11763.33",
                "2026-11-20 realizado | 0.00 | 200.00 | 0.00 | 11963.33",
                "2026-11-25 realizado | 0.00 | 0.00 | 150.00 | 11813.33",
            ),
            rows(read),
        )
        assertEquals("10500.00 11813.33 0.00 0.00 11813.33", ends(read))
    }

    /** O vencido a pagar já saiu do saldo inicial, e não sai de novo. */
    @Test fun aFuturePeriodIsTheExample() {
        val read = flow("2027-01-01", "2027-01-31")
        assertEquals(
            listOf(
                "2027-01-05 previsto | 0.00 | 0.00 | 1200.00 | 10775.17",
                "2027-01-08 previsto | 0.00 | 600.00 | 0.00 | 11375.17",
            ),
            rows(read),
        )
        assertEquals("11975.17 11375.17 545.50 900.00 12275.17", ends(read))
    }

    /** O saldo final de um período é o inicial do seguinte, seja qual for o dia do corte: antes de hoje, nele ou depois. */
    @Test fun onePeriodOpensWhereTheOtherClosed() {
        val cuts = generateSequence(day("2026-10-01")) { it.plusDays(1) }.takeWhile { it < day("2027-01-31") }.toList()
        assertEquals(122, cuts.size)
        for (cut in cuts) {
            val next = flow(cut.plusDays(1).toString(), "2027-01-31")
            assertEquals(flow("2026-10-01", cut.toString()).closing, next.opening, "corte em $cut")
            assertEquals("11375.17", next.closing.toString(), "corte em $cut")
        }
    }

    /** O vencido só aparece quando o período chega a hoje. O que vence hoje não venceu: é previsto do dia. */
    @Test fun theOverdueCountsFromTodayOn() {
        assertEquals("10567.33 10567.33 0.00 0.00 10567.33", ends(flow("2026-12-10", "2026-12-14")))
        assertEquals("10567.33 11821.83 545.50 900.00 12721.83", ends(flow(TODAY, TODAY)))
        assertEquals("11821.83 11821.83 545.50 900.00 12721.83", ends(flow("2026-12-16", "2026-12-16")))
    }

    /** As linhas de hoje não descontam o vencido a pagar, que sai logo depois delas: a última fica acima do saldo final. */
    @Test fun aPeriodEndingTodayClosesBelowItsLastRow() {
        val read = flow(TODAY, TODAY)
        assertEquals(
            listOf(
                "2026-12-15 realizado | 0.00 | 1300.00 | 0.00 | 11867.33",
                "2026-12-15 previsto | 0.00 | 500.00 | 0.00 | 12367.33",
            ),
            rows(read),
        )
        assertEquals("11821.83", read.closing.toString())
        assertEquals(read.closing, read.days.last().balance - read.overduePayable)
    }

    /** O vencido a pagar sai logo depois de hoje: sem valor nenhum no dia, hoje vem assim mesmo, com o saldo dele. */
    @Test fun todayComesWithoutValuesWhenThereIsSomethingOverdueToPay() {
        val yesterday = OutstandingAmount(day("2026-12-14"), PAYABLE, money("30.00"))
        val tomorrow = OutstandingAmount(day("2026-12-16"), RECEIVABLE, money("5.00"))
        fun read(vararg open: OutstandingAmount) =
            flow("2026-12-01", "2026-12-31", listOf(moved("2026-12-02", "10.00", "0")), listOf(opened[1]), open.toList())
        val second = "2026-12-02 realizado | 0.00 | 10.00 | 0.00 | 510.00"
        assertEquals(
            listOf(second, "2026-12-15 realizado | 0.00 | 0.00 | 0.00 | 510.00", "2026-12-16 previsto | 0.00 | 5.00 | 0.00 | 485.00"),
            rows(read(yesterday, tomorrow)),
        )
        assertEquals(listOf(second, "2026-12-16 previsto | 0.00 | 5.00 | 0.00 | 515.00"), rows(read(tomorrow)))
        assertEquals(listOf(second), rows(read(yesterday.copy(kind = RECEIVABLE))))
        val today = yesterday.copy(dueDate = day(TODAY))
        assertEquals(listOf(second, "2026-12-15 previsto | 0.00 | 0.00 | 30.00 | 480.00"), rows(read(yesterday, today)))
    }

    /** A conta aberta no dia de um movimento fica na linha dele, em coluna própria; a aberta sem dinheiro não faz linha. */
    @Test fun anAccountOpenedMidPeriodIsNotInflow() {
        val accounts = listOf("70.00", "-20.00").map { opening("2026-12-02", it) } + opening("2026-12-03", "0")
        val read = flow("2026-12-01", "2026-12-14", listOf(moved("2026-12-02", "1.00", "3.00")), accounts)
        assertEquals(listOf("2026-12-02 realizado | 50.00 | 1.00 | 3.00 | 48.00"), rows(read))
        assertEquals("0.00 48.00 0.00 0.00 48.00", ends(read))
    }

    /** Duas naturezas no mesmo vencimento são uma linha só. */
    @Test fun theForecastOfADayIsOneRow() {
        val open = listOf(RECEIVABLE to "9.00", PAYABLE to "4.00").map { (kind, amount) ->
            OutstandingAmount(day("2026-12-20"), kind, money(amount))
        }
        val read = flow("2026-12-16", "2026-12-31", emptyList(), emptyList(), open)
        assertEquals(listOf("2026-12-20 previsto | 0.00 | 9.00 | 4.00 | 5.00"), rows(read))
    }

    @Test fun aPeriodWithoutFactsIsAllZeros() {
        for ((from, until) in listOf("2026-11-01" to "2026-11-30", "2026-12-01" to "2026-12-31", "2027-01-01" to "2027-01-31")) {
            val read = flow(from, until, emptyList(), emptyList(), emptyList())
            assertEquals(emptyList<String>() to "0.00 0.00 0.00 0.00 0.00", rows(read) to ends(read))
        }
    }
}

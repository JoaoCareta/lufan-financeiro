package finance

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.reports.domain.AccountAmount
import finance.reports.domain.IncomeStatement
import finance.reports.domain.Regime
import finance.reports.domain.StatementLine
import finance.reports.domain.StatementSection
import finance.shared.kernel.Money
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind
import finance.titles.api.TitleKind.PAYABLE
import finance.titles.api.TitleKind.RECEIVABLE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.YearMonth
import java.util.UUID

/** O DRE a partir do que as portas publicam. Os números do trimestre são os de `docs/qa/fase-2-exemplo.md`, seções 3 e 4. */
@Tag("unit")
class IncomeStatementTest {
    private val october = YearMonth.of(2026, 10)
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val quarter = listOf(october, november, december)

    private fun account(code: String?, name: String, group: String, nature: Nature, usable: Boolean = true) =
        ChartAccountSummary(ChartAccountId(UUID.randomUUID()), code, name, group, nature, usable)

    private val rental = account("1.10", "Locação de equipamentos", "Outras receitas", Nature.REVENUE)
    private val sales = account("1.01", "Vendas", "Receita operacional", Nature.REVENUE)
    private val services = account("1.02", "Serviços", "Receita operacional", Nature.REVENUE)
    private val rent = account("2.01", "Aluguel", "Despesas fixas", Nature.EXPENSE)
    private val internet = account("2.02", "Internet", "Despesas fixas", Nature.EXPENSE, usable = false)
    private val suppliers = account("3.01", "Fornecedores", "Despesas variáveis", Nature.EXPENSE)
    private val freight = account("3.02", "Fretes", "Despesas variáveis", Nature.EXPENSE)
    private val chart = listOf(freight, suppliers, internet, rent, services, sales, rental)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun amount(month: YearMonth, account: ChartAccountSummary, amount: String) = AccountAmount(month, account.id, money(amount))

    private fun settled(
        month: YearMonth,
        kind: TitleKind,
        account: ChartAccountSummary,
        principal: String,
        interest: String = "0",
        fine: String = "0",
        discount: String = "0",
    ) = SettledAmount(month, kind, account.id, money(principal), money(interest), money(fine), money(discount))

    /** As liquidações e os estornos do exemplo, somados por mês e conta. */
    private val settlements = listOf(
        settled(october, RECEIVABLE, sales, "733.33"),
        settled(october, PAYABLE, suppliers, "450.00", discount = "30.00"),
        settled(november, RECEIVABLE, sales, "200.00"),
        settled(november, RECEIVABLE, services, "900.00", discount = "50.00"),
        settled(november, PAYABLE, rent, "1200.00"),
        settled(november, PAYABLE, internet, "150.00"),
        settled(november, PAYABLE, suppliers, "700.00"),
        settled(december, RECEIVABLE, sales, "1433.33", interest = "4.00", fine = "2.67"),
        settled(december, RECEIVABLE, services, "-900.00", discount = "-50.00"),
        settled(december, PAYABLE, rent, "1200.00", interest = "12.00", fine = "24.00"),
        settled(december, PAYABLE, suppliers, "-700.00"),
    )

    private fun statement(
        regime: Regime,
        amounts: List<AccountAmount>,
        settled: List<SettledAmount> = emptyList(),
        months: List<YearMonth> = quarter,
        accounts: List<ChartAccountSummary> = chart,
    ) = IncomeStatement.of(regime, months, amounts, settled, accounts.associateBy { it.id })

    private fun cash(settled: List<SettledAmount>) =
        statement(Regime.CASH, settled.map { AccountAmount(it.month, it.account, it.principal) }, settled)

    private fun row(name: String, amounts: List<Money>, total: Money) = "$name | ${amounts.joinToString(" | ")} | $total"

    /** Uma linha como no exemplo, com o código antes do nome (`2.01 Aluguel`). A dos juros e a dos descontos não têm código. */
    private fun row(line: StatementLine) = row(listOfNotNull(line.code, line.name).joinToString(" "), line.amounts, line.total)

    private fun rows(section: StatementSection) = section.groups.flatMap { group ->
        group.accounts.map(::row) + row("= ${group.name}", group.totals, group.total)
    } + section.financial.map(::row) + row("= Total", section.totals, section.total)

    @Test fun theAccrualStatementIsTheExample() {
        val accrued = listOf(
            amount(october, sales, "1000.00"),
            amount(october, rent, "1200.00"),
            amount(october, suppliers, "900.00"),
            amount(november, sales, "1800.00"),
            amount(november, services, "900.00"),
            amount(november, rent, "1200.00"),
            amount(november, internet, "150.00"),
            amount(november, freight, "95.50"),
            amount(december, rental, "600.00"),
            amount(december, rent, "1200.00"),
            amount(december, freight, "180.00"),
        )
        val read = statement(Regime.ACCRUAL, accrued, settlements)
        assertEquals(Regime.ACCRUAL to quarter, read.regime to read.months)
        assertEquals(
            listOf(
                "1.10 Locação de equipamentos | 0.00 | 0.00 | 600.00 | 600.00",
                "= Outras receitas | 0.00 | 0.00 | 600.00 | 600.00",
                "1.01 Vendas | 1000.00 | 1800.00 | 0.00 | 2800.00",
                "1.02 Serviços | 0.00 | 900.00 | 0.00 | 900.00",
                "= Receita operacional | 1000.00 | 2700.00 | 0.00 | 3700.00",
                "Juros e multas recebidos | 0.00 | 0.00 | 6.67 | 6.67",
                "Descontos obtidos | 30.00 | 0.00 | 0.00 | 30.00",
                "= Total | 1030.00 | 2700.00 | 606.67 | 4336.67",
            ),
            rows(read.revenues),
        )
        assertEquals(
            listOf(
                "2.01 Aluguel | 1200.00 | 1200.00 | 1200.00 | 3600.00",
                "2.02 Internet | 0.00 | 150.00 | 0.00 | 150.00",
                "= Despesas fixas | 1200.00 | 1350.00 | 1200.00 | 3750.00",
                "3.01 Fornecedores | 900.00 | 0.00 | 0.00 | 900.00",
                "3.02 Fretes | 0.00 | 95.50 | 180.00 | 275.50",
                "= Despesas variáveis | 900.00 | 95.50 | 180.00 | 1175.50",
                "Juros e multas pagos | 0.00 | 0.00 | 36.00 | 36.00",
                "Descontos concedidos | 0.00 | 50.00 | -50.00 | 0.00",
                "= Total | 2100.00 | 1495.50 | 1366.00 | 4961.50",
            ),
            rows(read.expenses),
        )
        assertEquals("Resultado | -1070.00 | 1204.50 | -759.33 | -624.83", row("Resultado", read.result, read.total))
    }

    /** O B2, recebido em duas partes, conta em cada mês o que entrou nele; o estorno é negativo no mês dele. */
    @Test fun theCashStatementIsTheExample() {
        val read = cash(settlements)
        assertEquals(Regime.CASH to quarter, read.regime to read.months)
        assertEquals(
            listOf(
                "1.01 Vendas | 733.33 | 200.00 | 1433.33 | 2366.66",
                "1.02 Serviços | 0.00 | 900.00 | -900.00 | 0.00",
                "= Receita operacional | 733.33 | 1100.00 | 533.33 | 2366.66",
                "Juros e multas recebidos | 0.00 | 0.00 | 6.67 | 6.67",
                "Descontos obtidos | 30.00 | 0.00 | 0.00 | 30.00",
                "= Total | 763.33 | 1100.00 | 540.00 | 2403.33",
            ),
            rows(read.revenues),
        )
        assertEquals(
            listOf(
                "2.01 Aluguel | 0.00 | 1200.00 | 1200.00 | 2400.00",
                "2.02 Internet | 0.00 | 150.00 | 0.00 | 150.00",
                "= Despesas fixas | 0.00 | 1350.00 | 1200.00 | 2550.00",
                "3.01 Fornecedores | 450.00 | 700.00 | -700.00 | 450.00",
                "= Despesas variáveis | 450.00 | 700.00 | -700.00 | 450.00",
                "Juros e multas pagos | 0.00 | 0.00 | 36.00 | 36.00",
                "Descontos concedidos | 0.00 | 50.00 | -50.00 | 0.00",
                "= Total | 450.00 | 2100.00 | 486.00 | 3036.00",
            ),
            rows(read.expenses),
        )
        assertEquals("Resultado | 313.33 | -1000.00 | 54.00 | -632.67", row("Resultado", read.result, read.total))
    }

    /** A liquidada e estornada no mesmo mês teve lançamento, e a linha dela fica, com zeros. Desconto que não houve não tem linha. */
    @Test fun anAccountThatNetsToZeroKeepsItsLine() {
        val read = cash(listOf(settled(november, RECEIVABLE, sales, "0.00")))
        assertEquals(
            listOf(
                "1.01 Vendas | 0.00 | 0.00 | 0.00 | 0.00",
                "= Receita operacional | 0.00 | 0.00 | 0.00 | 0.00",
                "= Total | 0.00 | 0.00 | 0.00 | 0.00",
            ),
            rows(read.revenues),
        )
        assertEquals(listOf("= Total | 0.00 | 0.00 | 0.00 | 0.00"), rows(read.expenses))
    }

    @Test fun aPeriodWithoutFactsIsAllZeros() {
        val read = statement(Regime.ACCRUAL, emptyList(), months = listOf(october))
        assertEquals(List(2) { listOf("= Total | 0.00 | 0.00") }, listOf(read.revenues, read.expenses).map(::rows))
        assertEquals(listOf(Money.ZERO) to Money.ZERO, read.result to read.total)
    }

    /** Os grupos pelo nome, sem separar os acentos nem a caixa; as contas pelo código, com as sem código no fim, por nome. */
    @Test fun groupsFollowTheirNamesAndAccountsTheirCodes() {
        val accounts = listOf(
            account(null, "Zelador", "Água e luz", Nature.EXPENSE),
            account(null, "água", "Água e luz", Nature.EXPENSE),
            account("9", "Aterro", "Água e luz", Nature.EXPENSE),
            account("10", "Zinco", "Água e luz", Nature.EXPENSE),
            account("1", "Banco", "bancos", Nature.EXPENSE),
            account("2", "Contador", "Administração", Nature.EXPENSE),
        )
        val read = statement(Regime.ACCRUAL, accounts.map { amount(october, it, "1.00") }, accounts = accounts)
        assertEquals(
            listOf(
                "Administração" to listOf("Contador"),
                "Água e luz" to listOf("Zinco", "Aterro", "água", "Zelador"),
                "bancos" to listOf("Banco"),
            ),
            read.expenses.groups.map { group -> group.name to group.accounts.map { it.name } },
        )
    }

    /** O mesmo nome de grupo nas duas naturezas são dois grupos, e o de conta em dois grupos, duas linhas. */
    @Test fun theSameNameInAnotherPlaceIsAnotherLine() {
        val accounts = listOf(
            account(null, "Diversos", "Outros", Nature.REVENUE),
            account(null, "Diversos", "Outros", Nature.EXPENSE),
            account(null, "Diversos", "Gerais", Nature.EXPENSE),
        )
        val read = statement(
            Regime.ACCRUAL,
            accounts.mapIndexed { index, account -> amount(october, account, "${index + 1}") },
            months = listOf(october),
            accounts = accounts,
        )
        assertEquals(listOf("Diversos | 1.00 | 1.00", "= Outros | 1.00 | 1.00", "= Total | 1.00 | 1.00"), rows(read.revenues))
        assertEquals(
            listOf(
                "Diversos | 3.00 | 3.00",
                "= Gerais | 3.00 | 3.00",
                "Diversos | 2.00 | 2.00",
                "= Outros | 2.00 | 2.00",
                "= Total | 5.00 | 5.00",
            ),
            rows(read.expenses),
        )
        assertEquals("-4.00", read.total.toString())
    }
}

package finance

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.reports.domain.CustomerAmount
import finance.reports.domain.Dashboard
import finance.reports.domain.DashboardMonth
import finance.reports.domain.GroupAmount
import finance.reports.domain.Regime
import finance.shared.kernel.Money
import finance.titles.api.OutstandingAmount
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind
import finance.titles.api.TitleKind.PAYABLE
import finance.titles.api.TitleKind.RECEIVABLE
import finance.treasury.api.AccountBalance
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** O painel a partir do que as portas publicam. Os números são os de `docs/qa/fase-2-exemplo.md`, seção 8, em 15/12/2026. */
@Tag("unit")
class DashboardTest {
    private val sales = account("Vendas", "Receita operacional", Nature.REVENUE)
    private val services = account("Serviços", "Receita operacional", Nature.REVENUE)
    private val rent = account("Aluguel", "Despesas fixas", Nature.EXPENSE)
    private val suppliers = account("Fornecedores", "Despesas variáveis", Nature.EXPENSE)
    private val chart = listOf(sales, services, rent, suppliers)

    private val settled = listOf(
        settled("2026-10", RECEIVABLE, sales, "733.33"),
        settled("2026-10", PAYABLE, suppliers, "450.00", discount = "30.00"),
        settled("2026-11", RECEIVABLE, sales, "200.00"),
        settled("2026-11", RECEIVABLE, services, "900.00", discount = "50.00"),
        settled("2026-11", PAYABLE, rent, "1350.00"),
        settled("2026-11", PAYABLE, suppliers, "700.00"),
        settled("2026-12", RECEIVABLE, sales, "1433.33", interest = "4.00", fine = "2.67"),
        settled("2026-12", RECEIVABLE, services, "-900.00", discount = "-50.00"),
        settled("2026-12", PAYABLE, rent, "1200.00", interest = "12.00", fine = "24.00"),
        settled("2026-12", PAYABLE, suppliers, "-700.00"),
    )
    private val outstanding = listOf(
        outstanding("2026-11-10", RECEIVABLE, "900.00"),
        outstanding("2026-11-30", PAYABLE, "450.00"),
        outstanding("2026-12-10", PAYABLE, "95.50"),
        outstanding("2026-12-15", RECEIVABLE, "500.00"),
        outstanding("2026-12-20", RECEIVABLE, "333.34"),
        outstanding("2026-12-22", PAYABLE, "180.00"),
        outstanding("2027-01-05", PAYABLE, "1200.00"),
        outstanding("2027-01-08", RECEIVABLE, "600.00"),
    )
    private val balances = listOf("Banco Exemplo" to "7877.33", "Banco Novo" to "3300.00", "Caixa" to "690.00").map { (name, amount) ->
        AccountBalance(FinancialAccountSummary(FinancialAccountId(UUID.randomUUID()), name, true), money(amount))
    }

    private fun account(name: String, group: String, nature: Nature) =
        ChartAccountSummary(ChartAccountId(UUID.randomUUID()), null, name, group, nature, true)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun settled(
        month: String,
        kind: TitleKind,
        account: ChartAccountSummary,
        principal: String,
        interest: String = "0",
        fine: String = "0",
        discount: String = "0",
    ) = SettledAmount(YearMonth.parse(month), kind, account.id, money(principal), money(interest), money(fine), money(discount))

    private fun outstanding(due: String, kind: TitleKind, balance: String) = OutstandingAmount(LocalDate.parse(due), kind, money(balance))

    private fun customer(name: String, amount: String) = CustomerAmount(name, money(amount))

    /** O painel de [month] com o que cada porta responderia a ele. */
    private fun dashboard(
        month: String? = null,
        settled: List<SettledAmount> = this.settled,
        accounts: List<ChartAccountSummary> = chart,
        outstanding: List<OutstandingAmount> = this.outstanding,
        balances: List<AccountBalance>? = this.balances,
        customers: List<CustomerAmount>? = emptyList(),
    ): Dashboard {
        val asked = DashboardMonth.of(month?.let(YearMonth::parse), LocalDate.parse("2026-12-15"))
        return Dashboard.of(
            asked,
            settled.filter { it.month in asked.evolution },
            accounts.associateBy { it.id },
            outstanding.filter { it.dueDate <= asked.dueUntil },
            balances,
            customers,
        )
    }

    /** Recebido, pago, resultado, a receber, a pagar, vencido a receber e vencido a pagar. */
    private fun numbers(read: Dashboard) = with(read) {
        listOf(received, paid, result, receivable, payable, overdueReceivable, overduePayable).joinToString(" ")
    }

    private fun groups(list: List<GroupAmount>) = list.map { "${it.name} ${it.amount}" }

    private fun evolution(read: Dashboard) = read.evolution.map { "${it.month} ${it.received} ${it.paid} ${it.result}" }

    /** O L, de 95,50, vence no mês e já passou: está em "a pagar" e em "vencido". O D vence hoje e não está vencido. */
    @Test fun theDashboardOfDecemberIsTheExample() {
        val read = dashboard()
        assertEquals(Regime.CASH to YearMonth.of(2026, 12), read.regime to read.month)
        assertEquals("590.00 536.00 54.00 833.34 275.50 900.00 545.50", numbers(read))
        assertEquals(balances to "11867.33", read.balances?.items to read.balances?.total.toString())
        assertEquals(listOf("Receita operacional 533.33"), groups(read.revenueByGroup))
        assertEquals(listOf("Despesas fixas 1200.00", "Despesas variáveis -700.00"), groups(read.expenseByGroup))
        val still = (1..9).map { "2026-0$it 0.00 0.00 0.00" }
        val moved = listOf("2026-10 733.33 420.00 313.33", "2026-11 1050.00 2050.00 -1000.00", "2026-12 590.00 536.00 54.00")
        assertEquals(still + moved, evolution(read))
    }

    /** O vencido é o de hoje em qualquer mês; no passado, o que venceu nele está nos dois lugares. */
    @Test fun theOverdueIgnoresTheMonth() {
        assertEquals("1050.00 2050.00 -1000.00 900.00 450.00 900.00 545.50", numbers(dashboard("2026-11")))
        assertEquals("733.33 420.00 313.33 0.00 0.00 900.00 545.50", numbers(dashboard("2026-10")))
    }

    /** O mês que não chegou mostra o que vence nele, sem nada recebido nem pago. */
    @Test fun aFutureMonthShowsWhatIsDueInIt() {
        val read = dashboard("2027-01")
        assertEquals("0.00 0.00 0.00 600.00 1200.00 900.00 545.50", numbers(read))
        assertEquals(listOf(emptyList<String>(), emptyList()), listOf(read.revenueByGroup, read.expenseByGroup).map(::groups))
        assertEquals("2026-02 0.00 0.00 0.00" to "2027-01 0.00 0.00 0.00", evolution(read).first() to evolution(read).last())
        assertEquals("11867.33", read.balances?.total.toString())
    }

    /** A ordem é do maior para o menor, com o empate pelo nome, sem separar os acentos nem a caixa. */
    @Test fun customersFollowTheAmountAndThenTheName() {
        val read = dashboard(
            customers = listOf(
                customer("Bruno", "-850.00"),
                customer("bia", "0.00"),
                customer("Água Viva", "10.00"),
                customer("abacate", "10.00"),
                customer("Zeca", "1300.00"),
                customer("Ana", "0.00"),
            ),
        )
        assertEquals(
            listOf("Zeca 1300.00", "abacate 10.00", "Água Viva 10.00", "Ana 0.00", "bia 0.00", "Bruno -850.00"),
            read.customers?.map { "${it.name} ${it.amount}" },
        )
    }

    private fun byGroup(vararg groups: Pair<String, String>): List<String> {
        val accounts = groups.map { (name) -> account("Conta", name, Nature.EXPENSE) }
        val paid = accounts.zip(groups) { account, (_, amount) -> settled("2026-12", PAYABLE, account, amount) }
        val read = dashboard(settled = paid, accounts = accounts)
        assertEquals(emptyList<GroupAmount>(), read.revenueByGroup)
        return groups(read.expenseByGroup)
    }

    /** Até seis, cada grupo tem a sua linha, também o que soma zero e o negativo, no fim. O empate é pelo nome. */
    @Test fun sixGroupsHaveTheirOwnLines() {
        assertEquals(
            listOf("Luz 30.00", "água 20.00", "Banco 20.00", "Copa 20.00", "Dia 0.00", "Zelo -5.00"),
            byGroup("Zelo" to "-5.00", "Dia" to "0.00", "Copa" to "20.00", "Banco" to "20.00", "água" to "20.00", "Luz" to "30.00"),
        )
    }

    /** Do sétimo em diante, os menores viram uma linha só, sem nome, com o negativo somado: a soma das linhas continua a do mês. */
    @Test fun theSmallestGroupsAreOneLineWithoutAName() {
        val seven = (1..7).map { "G$it" to "${10 - it}.00" }.toTypedArray()
        assertEquals("null 3.00" to 7, byGroup(*seven).last() to byGroup(*seven).size)
        assertEquals(
            listOf("G1 9.00", "G2 8.00", "G3 7.00", "G4 6.00", "G5 5.00", "G6 4.00", "null -47.00"),
            byGroup("Estorno" to "-50.00", *seven),
        )
    }

    /** O grupo que a empresa chamou de "Demais" é um grupo como os outros, com nome. */
    @Test fun aGroupNamedLikeTheRestIsNotTheRest() {
        val groups = listOf("Demais" to "90.00") + (1..6).map { "G$it" to "$it.00" }
        assertEquals(
            listOf("Demais 90.00", "G6 6.00", "G5 5.00", "G4 4.00", "G3 3.00", "G2 2.00", "null 1.00"),
            byGroup(*groups.toTypedArray()),
        )
    }

    @Test fun anEmptyCompanyHasZerosAndEmptyLists() {
        val read = dashboard(settled = emptyList(), outstanding = emptyList(), balances = emptyList())
        assertEquals("0.00 0.00 0.00 0.00 0.00 0.00 0.00", numbers(read))
        assertEquals("[] 0.00", "${read.balances?.items} ${read.balances?.total}")
        assertEquals(listOf(emptyList<Any>(), emptyList(), emptyList()), listOf(read.revenueByGroup, read.expenseByGroup, read.customers))
        assertEquals((1..12).map { "2026-%02d 0.00 0.00 0.00".format(it) }, evolution(read))
    }

    /** O bloco sem permissão não vem, e não vem vazio: quem vê e não tem nada recebe a lista vazia. */
    @Test fun aBlockWithoutPermissionIsAbsent() {
        val read = dashboard(balances = null, customers = null)
        assertNull(read.balances)
        assertNull(read.customers)
        assertEquals("590.00 536.00 54.00 833.34 275.50 900.00 545.50", numbers(read))
    }
}

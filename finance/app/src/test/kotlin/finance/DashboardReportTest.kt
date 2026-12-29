package finance

import finance.access.api.Permission
import finance.access.api.Permission.PARTIES_OPEN
import finance.access.api.Permission.PAYABLES_OPEN
import finance.access.api.Permission.RECEIVABLES_OPEN
import finance.access.api.Permission.REPORTS_OPEN
import finance.access.api.Permission.TREASURY_BALANCES
import finance.access.api.Permission.TREASURY_OPEN
import finance.shared.kernel.CompanyId
import finance.titles.api.TitleKind.RECEIVABLE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/** O painel pela rota, no dia do exemplo. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(CashFlowReportTest.ExampleDay::class)
@Transactional
class DashboardReportTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val company = "painel-${UUID.randomUUID()}"
    private val sibling = "$company-b"

    private fun person(vararg rights: Permission) = db.createAccount().also { db.join(company, it, *rights) }

    /** Quem vê o painel inteiro, sem consultar os títulos. */
    private fun reader() = person(REPORTS_OPEN, TREASURY_OPEN, TREASURY_BALANCES, PARTIES_OPEN)

    private fun call(route: String, by: UUID, company: String = this.company) = mvc.get("/api/companies/$company/reports/$route") {
        with(Demo.token(by))
        header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
    }

    private fun read(route: String, by: UUID): JsonNode = json.readTree(
        call(route, by).andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8),
    )

    private fun numbers(read: JsonNode) =
        listOf("received", "paid", "result", "receivable", "payable", "overdueReceivable", "overduePayable")
            .joinToString(" ") { read[it].stringValue() }

    private fun named(list: JsonNode) = list.values().map { "${it["name"].stringValue()} ${it["amount"].stringValue()}" }

    private fun balances(read: JsonNode) =
        read["balances"]["items"].values().map { "${it["account"]["name"].stringValue()} ${it["balance"].stringValue()}" }

    private fun evolution(read: JsonNode) = read["evolution"].values().map { month ->
        listOf("month", "received", "paid", "result").joinToString(" ") { month[it].stringValue() }
    }

    /** Seção 8, com uma vizinha igual. */
    @Test fun theDashboardOfDecemberIsTheExample() {
        for (id in listOf(sibling, company)) ExampleQuarter(db, CompanyId(id))
        val read = read("dashboard?month=2026-12", reader())
        assertEquals("cash" to "2026-12", read["regime"].stringValue() to read["month"].stringValue())
        assertEquals("590.00 536.00 54.00 833.34 275.50 900.00 545.50", numbers(read))
        assertEquals(listOf("Banco Exemplo 7877.33", "Banco Novo 3300.00", "Caixa 690.00"), balances(read))
        assertEquals("11867.33", read["balances"]["total"].stringValue())
        assertEquals(listOf("Receita operacional 533.33"), named(read["revenueByGroup"]))
        assertEquals(listOf("Despesas fixas 1200.00", "Despesas variáveis -700.00"), named(read["expenseByGroup"]))
        assertEquals(listOf("Cliente Cedro 1300.00", "Cliente Aurora 140.00", "Cliente Bromélia -850.00"), named(read["customers"]))
        val still = (1..9).map { "2026-0$it 0.00 0.00 0.00" }
        val moved = listOf("2026-10 733.33 420.00 313.33", "2026-11 1050.00 2050.00 -1000.00", "2026-12 590.00 536.00 54.00")
        assertEquals(still + moved, evolution(read))
    }

    /** O resultado de cada um dos doze meses e os grupos do mês são os do DRE por caixa. */
    @Test fun theDashboardAgreesWithTheCashStatement() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        val year = read("income-statement?regime=cash&from=2026-01&until=2026-12", by)
        val results = read("dashboard", by)["evolution"].values().map { it["result"].stringValue() }
        assertEquals(year["result"].values().map { it.stringValue() }, results)
        assertEquals(12, results.size)
        for (month in listOf("2026-10", "2026-11", "2026-12")) {
            val statement = read("income-statement?regime=cash&from=$month&until=$month", by)
            val dashboard = read("dashboard?month=$month", by)
            for ((section, groups) in listOf("revenues" to "revenueByGroup", "expenses" to "expenseByGroup")) {
                val expected = statement[section]["groups"].values().map { "${it["name"].stringValue()} ${it["total"].stringValue()}" }
                assertEquals(expected.toSet(), named(dashboard[groups]).toSet(), "$month, $groups")
            }
        }
    }

    /** Sem o mês, o corrente da empresa: em UTC já é outro dia. O vencido e os saldos são os de hoje em qualquer mês. */
    @Test fun theMonthChangesEverythingButTheOverdueAndTheBalances() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        assertEquals(read("dashboard?month=2026-12", by), read("dashboard", by))
        val past = read("dashboard?month=2026-11", by)
        assertEquals("1050.00 2050.00 -1000.00 900.00 450.00 900.00 545.50", numbers(past))
        assertEquals(listOf("Cliente Bromélia 850.00", "Cliente Aurora 200.00"), named(past["customers"]))
        val future = read("dashboard?month=2027-01", by)
        assertEquals("0.00 0.00 0.00 600.00 1200.00 900.00 545.50", numbers(future))
        assertEquals(emptyList<String>(), listOf("revenueByGroup", "expenseByGroup", "customers").flatMap { named(future[it]) })
        assertEquals("2026-02 0.00 0.00 0.00" to "2027-01 0.00 0.00 0.00", evolution(future).first() to evolution(future).last())
        for (read in listOf(past, future)) assertEquals("11867.33", read["balances"]["total"].stringValue())
    }

    /** A conta e o cliente inativos continuam. */
    @Test fun theInactiveStay() {
        val quarter = ExampleQuarter(db, CompanyId(company))
        db.update("update financial_account set active=false where company_id=? and id=?", company, quarter.safe)
        db.update("update party set active=false where company_id=? and id=?", company, quarter.cedro.value)
        val read = read("dashboard", reader())
        assertEquals(listOf(true, true, false), read["balances"]["items"].values().map { it["account"]["active"].booleanValue() })
        assertEquals("11867.33", read["balances"]["total"].stringValue())
        assertEquals("Cliente Cedro 1300.00", named(read["customers"]).first())
    }

    /** Dez clientes pagaram, e só vêm os oito que mais pagaram, com o empate pelo nome. */
    @Test fun onlyTheEightLargestCustomersCome() {
        with(Bookkeeping(db, CompanyId(company))) {
            val sales = chartAccount(RECEIVABLE, "Vendas")
            val bank = financialAccount("Banco", "2026-11-30", "0.00")
            for ((index, name) in listOf("J", "I", "H", "G", "F", "E", "D", "C", "Zeca", "ana").withIndex()) {
                val amount = "${minOf(index + 1, 9)}0.00"
                settle(title(RECEIVABLE, party(name), sales, "2026-12", "2026-12-10", amount), "2026-12-10", bank, amount)
            }
        }
        val read = read("dashboard", reader())
        assertEquals(
            listOf("ana 90.00", "Zeca 90.00", "C 80.00", "D 70.00", "E 60.00", "F 50.00", "G 40.00", "H 30.00"),
            named(read["customers"]),
        )
        assertEquals("540.00", read["received"].stringValue())
    }

    /**
     * Quem só abre os relatórios lê os totais, sem saldo nem cliente, e a resposta não traz nome nem id de nenhum deles. Consultar a
     * Tesouraria sem ver os saldos não basta.
     */
    @Test fun eachBlockNeedsThePermissionOfItsModule() {
        val quarter = ExampleQuarter(db, CompanyId(company))
        fun blocks(vararg rights: Permission) = read("dashboard", person(REPORTS_OPEN, *rights)).let { read ->
            assertEquals("590.00 536.00 54.00 833.34 275.50 900.00 545.50", numbers(read))
            listOf("balances", "customers").filterNot { read[it].isNull }
        }
        assertEquals(emptyList<String>(), blocks())
        assertEquals(emptyList<String>(), blocks(TREASURY_OPEN, PAYABLES_OPEN, RECEIVABLES_OPEN))
        assertEquals(emptyList<String>(), blocks(TREASURY_BALANCES))
        assertEquals(listOf("balances"), blocks(TREASURY_OPEN, TREASURY_BALANCES))
        assertEquals(listOf("customers"), blocks(PARTIES_OPEN))
        val text = read("dashboard", person(REPORTS_OPEN)).toString()
        val hidden = listOf("Cliente", "Banco", "7877.33", "11867.33", "1300.00", "140.00", "${quarter.bank}", "${quarter.cedro.value}")
        assertEquals(emptyList<String>(), hidden.filter { it in text })
    }

    @Test fun onlyWhoOpensTheReportsSeesTheDashboard() {
        db.createCompany(company)
        val by = person(TREASURY_OPEN, TREASURY_BALANCES, PARTIES_OPEN, PAYABLES_OPEN, RECEIVABLES_OPEN)
        call("dashboard", by).andExpect { status { isForbidden() } }
    }

    /** A empresa sem nada ao lado de uma cheia, e a que não é da pessoa. */
    @Test fun aDashboardIsOfOneCompany() {
        ExampleQuarter(db, CompanyId(sibling))
        db.createCompany(company)
        val by = reader()
        val read = read("dashboard", by)
        assertEquals("0.00 0.00 0.00 0.00 0.00 0.00 0.00", numbers(read))
        assertTrue(listOf("revenueByGroup", "expenseByGroup", "customers").all { read[it].isArray && read[it].isEmpty })
        assertEquals(emptyList<String>() to "0.00", balances(read) to read["balances"]["total"].stringValue())
        assertEquals((1..12).map { "2026-%02d 0.00 0.00 0.00".format(it) }, evolution(read))
        for (closed in listOf(sibling, Demo.OTHER_COMPANY)) call("dashboard", by, closed).andExpect { status { isForbidden() } }
    }

    @Test fun aRefusedMonthSaysWhatToFix() {
        db.createCompany(company)
        val by = reader()
        val refusals = mapOf(
            "1999-12" to "Informe um período entre 2000 e 2100.",
            "2101-01" to "Informe um período entre 2000 e 2100.",
            "2026-13" to "Dados inválidos.",
        )
        for ((month, error) in refusals) {
            call("dashboard?month=$month", by).andExpect {
                status { isBadRequest() }
                jsonPath("$.error") { value(error) }
            }
        }
    }
}

package finance

import finance.access.api.Permission
import finance.access.api.Permission.PAYABLES_OPEN
import finance.access.api.Permission.RECEIVABLES_OPEN
import finance.access.api.Permission.REPORTS_OPEN
import finance.access.api.Permission.TREASURY_BALANCES
import finance.access.api.Permission.TREASURY_OPEN
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

/** O fluxo de caixa pela rota, no dia do exemplo: 15/12/2026 em São Paulo, quando em UTC já é dia 16. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(CashFlowReportTest.ExampleDay::class)
@Transactional
class CashFlowReportTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    @TestConfiguration
    class ExampleDay {
        @Bean
        @Primary
        fun exampleClock(): Clock = Clock.fixed(Instant.parse("2026-12-16T01:00:00Z"), ZoneOffset.UTC)
    }

    private val company = "fluxo-${UUID.randomUUID()}"
    private val sibling = "$company-b"

    /** Uma pessoa com a permissão dos relatórios e a dos saldos, e nenhuma de títulos. */
    private fun reader(company: String = this.company) = person(company, REPORTS_OPEN, TREASURY_OPEN, TREASURY_BALANCES)

    private fun person(company: String, vararg rights: Permission) = db.createAccount().also { db.join(company, it, *rights) }

    private fun call(route: String, by: UUID, company: String = this.company) = mvc.get("/api/companies/$company/$route") {
        with(Demo.token(by))
        header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
    }

    private fun read(route: String, by: UUID): JsonNode = json.readTree(
        call(route, by).andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8),
    )

    private fun flow(by: UUID, from: String, until: String) = read("reports/cash-flow?from=$from&until=$until", by)

    private fun rows(flow: JsonNode) = flow["days"].values().map { day ->
        val amounts = listOf("opened", "inflow", "outflow", "balance").joinToString(" | ") { day[it].stringValue() }
        "${day["date"].stringValue()} ${if (day["forecast"].booleanValue()) "previsto" else "realizado"} | $amounts"
    }

    private fun ends(flow: JsonNode) = listOf("opening", "closing", "overduePayable", "overdueReceivable", "closingIfCollected")
        .joinToString(" ") { flow[it].stringValue() }

    /** Seção 5, com uma vizinha igual. A transferência e o estorno dela não aparecem. */
    @Test fun aPeriodAcrossTodayIsTheExample() {
        for (id in listOf(sibling, company)) ExampleQuarter(db, CompanyId(id))
        val read = flow(reader(), "2026-11-01", "2026-12-31")
        assertEquals("cash" to "2026-12-15", read["regime"].stringValue() to read["today"].stringValue())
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

    /** Seções 6 e 7: o passado não tem vencido, e no futuro o vencido a pagar já saiu do saldo inicial. */
    @Test fun thePastAndTheFutureAreTheExample() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        val past = flow(by, "2026-10-01", "2026-11-30")
        assertEquals("10500.00 11813.33 0.00 0.00 11813.33" to 9, ends(past) to past["days"].size())
        val future = flow(by, "2027-01-01", "2027-01-31")
        assertEquals("11975.17 11375.17 545.50 900.00 12275.17", ends(future))
        assertEquals(
            listOf(
                "2027-01-05 previsto | 0.00 | 0.00 | 1200.00 | 10775.17",
                "2027-01-08 previsto | 0.00 | 600.00 | 0.00 | 11375.17",
            ),
            rows(future),
        )
    }

    /** O saldo realizado de hoje é a soma dos saldos que a Tesouraria mostra, conta a conta. */
    @Test fun theRealizedBalanceOfTodayIsTheSumOfTheAccounts() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        val today = flow(by, "2026-12-01", "2026-12-15")["days"].values().last { !it["forecast"].booleanValue() }
        val accounts = read("treasury/accounts", by)["items"].values().sumOf { BigDecimal(it["balance"].stringValue()) }
        assertEquals("2026-12-15 11867.33", "${today["date"].stringValue()} $accounts")
        assertEquals(today["balance"].stringValue(), accounts.toString())
    }

    /** O saldo final de um período é o inicial do seguinte, com o corte antes de hoje, nele e depois. */
    @Test fun onePeriodOpensWhereTheOtherClosed() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        for (cut in listOf("2026-11-15", "2026-12-14", "2026-12-15", "2026-12-20").map(LocalDate::parse)) {
            val closing = flow(by, "2026-10-01", "$cut")["closing"]
            val next = flow(by, "${cut.plusDays(1)}", "2027-01-31")
            assertEquals(closing, next["opening"], "corte em $cut")
            assertEquals("11375.17", next["closing"].stringValue(), "corte em $cut")
        }
    }

    /** Sem período, o mês corrente da empresa; com uma ponta só, até o começo ou o fim do mês dela. */
    @Test fun withoutAPeriodTheFlowIsOfTheCurrentMonth() {
        ExampleQuarter(db, CompanyId(company))
        val by = reader()
        assertEquals(flow(by, "2026-12-01", "2026-12-31"), read("reports/cash-flow", by))
        assertEquals(flow(by, "2026-11-10", "2026-11-30"), read("reports/cash-flow?from=2026-11-10", by))
        assertEquals(flow(by, "2026-11-01", "2026-11-10"), read("reports/cash-flow?until=2026-11-10", by))
    }

    @Test fun aRefusedPeriodSaysWhatToFix() {
        db.createCompany(company)
        val by = reader()
        val refusals = mapOf(
            "from=2026-01-15&until=2027-01-15" to "O período máximo é de 12 meses.",
            "from=2026-02-02&until=2026-02-01" to "A data inicial não pode ser posterior à data final.",
            "until=1999-12-31" to "Informe um período entre 2000 e 2100.",
            "from=2026-02-30" to "Dados inválidos.",
        )
        for ((query, error) in refusals) {
            call("reports/cash-flow?$query", by).andExpect {
                status { isBadRequest() }
                jsonPath("$.error") { value(error) }
            }
        }
    }

    /** A empresa sem nada ao lado de uma cheia, e a que não é da pessoa. */
    @Test fun aFlowIsOfOneCompany() {
        ExampleQuarter(db, CompanyId(sibling))
        db.createCompany(company)
        val by = reader()
        val read = flow(by, "2026-10-01", "2027-01-31")
        assertEquals(emptyList<String>() to "0.00 0.00 0.00 0.00 0.00", rows(read) to ends(read))
        for (closed in listOf(sibling, Demo.OTHER_COMPANY)) call("reports/cash-flow", by, closed).andExpect { status { isForbidden() } }
    }

    /** O relatório inteiro é saldo: a permissão dos relatórios sozinha não o abre, e a dos saldos também não. */
    @Test fun theFlowNeedsTheReportsAndTheBalances() {
        db.createCompany(company)
        val titles = arrayOf(PAYABLES_OPEN, RECEIVABLES_OPEN)
        val refused = listOf(
            person(company, REPORTS_OPEN, TREASURY_OPEN, *titles),
            person(company, TREASURY_OPEN, TREASURY_BALANCES, *titles),
        )
        for (by in refused) call("reports/cash-flow", by).andExpect { status { isForbidden() } }
        call("reports/cash-flow", reader()).andExpect { status { isOk() } }
    }
}

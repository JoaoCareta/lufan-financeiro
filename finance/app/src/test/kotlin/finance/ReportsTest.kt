package finance

import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

private const val STATEMENT = "reports/income-statement"
private const val QUARTER = "from=2026-10&until=2026-12"

/** Os relatórios pela rota. A [reader] só tem a permissão deles, sem nenhuma de títulos, tesouraria ou plano de contas. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReportsTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper, val calendar: CompanyDirectory) {
    private val company = "relatorio-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val reader = UUID.randomUUID()

    @BeforeEach fun person() {
        db.createAccount(id = reader)
    }

    /** A [company] com os fatos que a [Bookkeeping] ou o [ExampleQuarter] gravam, e a [reader] nela. */
    private fun <T> opened(company: String = this.company, books: (CompanyId) -> T): T =
        books(CompanyId(company)).also { db.join(company, reader, Permission.REPORTS_OPEN) }

    private fun call(
        route: String,
        by: UUID = reader,
        company: String = this.company,
        method: HttpMethod = HttpMethod.GET,
        body: Map<String, Any?>? = null,
    ) = mvc.request(method, "/api/companies/$company/$route") {
        with(Demo.token(by))
        header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
        if (body != null) {
            contentType = APPLICATION_JSON
            content = json.writeValueAsString(body)
        }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    private fun statement(query: String, company: String = this.company) = call("$STATEMENT?$query", company = company).body()

    private fun texts(list: JsonNode) = list.values().map { it.stringValue() }

    /** A seção como a tabela do exemplo: as contas de cada grupo, o grupo, as linhas financeiras e o total. */
    private fun rows(section: JsonNode): List<String> {
        fun row(name: String, amounts: JsonNode, of: JsonNode) =
            "$name | ${texts(amounts).joinToString(" | ")} | ${of["total"].stringValue()}"
        fun lines(list: JsonNode) = list.values().map { line ->
            val code = line["code"].takeUnless { it.isNull }?.stringValue()
            row(listOfNotNull(code, line["name"].stringValue()).joinToString(" "), line["amounts"], line)
        }
        return section["groups"].values().flatMap { lines(it["accounts"]) + row("= ${it["name"].stringValue()}", it["totals"], it) } +
            lines(section["financial"]) + row("= Total", section["totals"], section)
    }

    /** Seção 3 do exemplo, com uma vizinha igual. A conta 2.02, já inativa, continua com a linha dela. */
    @Test fun theAccrualStatementIsTheExample() {
        for (id in listOf(sibling, company)) opened(id) { ExampleQuarter(db, it) }
        val read = statement("$QUARTER&regime=accrual")
        assertEquals(read, statement(QUARTER), "sem dizer o regime, é por competência")
        assertEquals("accrual" to listOf("2026-10", "2026-11", "2026-12"), read["regime"].stringValue() to texts(read["months"]))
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
            rows(read["revenues"]),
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
            rows(read["expenses"]),
        )
        assertEquals(listOf("-1070.00", "1204.50", "-759.33") to "-624.83", texts(read["result"]) to read["total"].stringValue())
    }

    /** Seção 4. O pagamento e o estorno do título cancelado continuam, cada um no mês dele. */
    @Test fun theCashStatementIsTheExample() {
        for (id in listOf(sibling, company)) opened(id) { ExampleQuarter(db, it) }
        val read = statement("$QUARTER&regime=cash")
        assertEquals("cash", read["regime"].stringValue())
        assertEquals(
            listOf(
                "1.01 Vendas | 733.33 | 200.00 | 1433.33 | 2366.66",
                "1.02 Serviços | 0.00 | 900.00 | -900.00 | 0.00",
                "= Receita operacional | 733.33 | 1100.00 | 533.33 | 2366.66",
                "Juros e multas recebidos | 0.00 | 0.00 | 6.67 | 6.67",
                "Descontos obtidos | 30.00 | 0.00 | 0.00 | 30.00",
                "= Total | 763.33 | 1100.00 | 540.00 | 2403.33",
            ),
            rows(read["revenues"]),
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
            rows(read["expenses"]),
        )
        assertEquals(listOf("313.33", "-1000.00", "54.00") to "-632.67", texts(read["result"]) to read["total"].stringValue())
    }

    /** A conta renomeada, movida de grupo e inativada leva junto o que já tinha, também nos meses passados. */
    @Test fun aMovedAccountTakesItsPastToTheCurrentGroup() {
        val quarter = opened { ExampleQuarter(db, it) }
        val variable = db.one("select group_id from chart_account where id=?", UUID::class.java, quarter.freight.value)
        db.update("update chart_account set group_id=?,name='Imóvel',active=false where id=?", variable, quarter.rent.value)
        val expenses = rows(statement("$QUARTER&regime=cash")["expenses"])
        assertEquals("2.02 Internet | 0.00 | 150.00 | 0.00 | 150.00", expenses.first())
        assertEquals("2.01 Imóvel | 0.00 | 1200.00 | 1200.00 | 2400.00", expenses[2])
        assertEquals("= Despesas variáveis | 450.00 | 1900.00 | 500.00 | 2850.00", expenses[4])
        assertEquals("= Total | 450.00 | 2100.00 | 486.00 | 3036.00", expenses.last())
    }

    /**
     * O resultado do DRE por caixa é a soma dos movimentos de liquidação e estorno. Tudo passa pelos comandos: juros, multa e desconto
     * nas duas naturezas, estorno no mesmo mês e em outro, título cancelado depois do estorno, transferência e o estorno dela.
     */
    @Test fun theCashResultIsTheSumOfTheMovements() {
        val books = opened { Bookkeeping(db, it) }
        val writer = db.createAccount()
        val modules = setOf("payables", "receivables", "treasury")
        db.join(company, writer, *Permission.entries.filter { it.module in modules }.toTypedArray())
        val (bank, safe) = listOf("Banco", "Caixa").map { books.financialAccount(it, "2026-01-01", "5000.00") }
        val party = books.party("Ana").value
        fun post(route: String, vararg fields: Pair<String, Any?>) =
            call(route, writer, method = HttpMethod.POST, body = mapOf("requestId" to UUID.randomUUID(), *fields)).body()

        fun title(route: String, nature: String, amount: String) = post(
            route,
            "installments" to 1,
            "partyId" to party,
            "accountId" to db.addChartAccount(company, nature, "Conta de $amount"),
            "description" to "Ensaio",
            "document" to null,
            "note" to null,
            "competence" to "2025-12",
            "dueDate" to "2026-01-31",
            "amount" to amount,
        )["title"]["id"].stringValue().let { "$route/$it" }

        /** Liquida e devolve o caminho da liquidação. */
        fun settle(title: String, date: String, principal: String, interest: String, fine: String, discount: String): String {
            val record = post(
                "$title/settlements",
                "date" to date,
                "principal" to principal,
                "interest" to interest,
                "fine" to fine,
                "discount" to discount,
                "accountId" to bank,
                "method" to "pix",
            )
            return "$title/settlements/" + record["settlements"].values().last { it["reversal"].isNull }["id"].stringValue()
        }

        fun reverse(settlement: String, date: String) = post("$settlement/reversal", "date" to date, "reason" to "Ensaio")

        val sale = title("receivables", "revenue", "1000.00")
        settle(sale, "2026-01-10", "400.00", "3.10", "2.05", "0")
        settle(sale, "2026-02-10", "300.00", "0", "0", "15.40")
        reverse(settle(sale, "2026-02-11", "100.00", "1.00", "0", "0"), "2026-02-12")
        val bill = title("payables", "expense", "800.00")
        reverse(settle(bill, "2026-01-15", "500.00", "7.00", "9.99", "0"), "2026-03-02")
        settle(bill, "2026-03-03", "800.00", "0", "0", "33.33")
        val double = title("payables", "expense", "250.00")
        reverse(settle(double, "2026-01-20", "250.00", "0", "0", "0"), "2026-02-01")
        call("$double/cancellation", writer, method = HttpMethod.POST, body = mapOf("reason" to "Em dobro", "revision" to 1)).body()
        val transfer = post(
            "treasury/transfers",
            "fromAccountId" to bank,
            "toAccountId" to safe,
            "date" to "2026-01-25",
            "amount" to "77.00",
            "description" to "Ensaio",
        )["id"].stringValue()
        post("treasury/transfers/$transfer/reversal", "date" to "2026-02-25")

        fun moved(month: String) = db.one(
            "select sum(amount) from cash_movement where company_id=? and transfer_id is null and date_format(occurred_on,'%Y-%m')=?",
            String::class.java,
            company,
            month,
        )
        val read = statement("from=2026-01&until=2026-03&regime=cash")
        assertEquals(listOf("-361.84", "534.60", "-249.68"), texts(read["result"]))
        assertEquals(texts(read["months"]).map(::moved), texts(read["result"]))
        assertEquals("-76.92", read["total"].stringValue())
    }

    @Test fun withoutAPeriodTheReportIsOfTheCurrentYear() {
        opened { Bookkeeping(db, it) }
        val year = calendar.today(CompanyId(company)).year
        assertEquals((1..12).map { "%d-%02d".format(year, it) }, texts(statement("")["months"]))
        assertEquals(listOf("2025-11", "2025-12"), texts(statement("from=2025-11")["months"]))
    }

    @Test fun aRefusedPeriodOrRegimeSaysWhatToFix() {
        opened { Bookkeeping(db, it) }
        val refusals = mapOf(
            "from=2025-04&until=2026-04" to "O período máximo é de 12 meses.",
            "from=2026-02&until=2026-01" to "A data inicial não pode ser posterior à data final.",
            "from=1999-01&until=1999-02" to "Informe um período entre 2000 e 2100.",
            "regime=CASH" to "Regime desconhecido.",
            "from=2026-13" to "Dados inválidos.",
        )
        for ((query, error) in refusals) {
            call("$STATEMENT?$query").andExpect {
                status { isBadRequest() }
                jsonPath("$.error") { value(error) }
            }
        }
    }

    /** A vizinha cheia não aparece em quem não tem nada, e quem não trabalha nela não a abre. */
    @Test fun aReportIsOfOneCompany() {
        ExampleQuarter(db, CompanyId(sibling))
        opened { Bookkeeping(db, it) }
        for (regime in listOf("accrual", "cash")) {
            val read = statement("$QUARTER&regime=$regime")
            val empty = listOf("= Total | 0.00 | 0.00 | 0.00 | 0.00")
            assertEquals(listOf(empty, empty), listOf("revenues", "expenses").map { rows(read[it]) })
        }
        for (closed in listOf(sibling, Demo.OTHER_COMPANY)) call(STATEMENT, company = closed).andExpect { status { isForbidden() } }
    }

    /** O relatório tem permissão própria: a dos títulos não o abre, e ele mostra os totais deles sem ela. */
    @Test fun onlyWhoOpensTheReportsSeesThem() {
        opened { ExampleQuarter(db, it) }
        val others = Permission.entries.filter { it != Permission.REPORTS_OPEN && it != Permission.ADMIN_OPEN }.toTypedArray()
        val clerk = db.createAccount().also { db.join(company, it, *others) }
        call(STATEMENT, clerk).andExpect { status { isForbidden() } }
        call("payables").andExpect { status { isForbidden() } }
        assertEquals("-624.83", statement(QUARTER)["total"].stringValue())
    }
}

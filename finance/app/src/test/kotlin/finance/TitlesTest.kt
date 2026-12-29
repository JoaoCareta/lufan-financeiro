package finance

import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.titles.api.TitlesChanged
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
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

private const val STALE = "Este cadastro mudou; recarregue antes de salvar."
private const val GONE = "Este título foi cancelado."
private const val MISSING = "Título não encontrado."

/** Os títulos pela rota: lançar, consultar, editar e cancelar. Cada teste abre um grupo com duas empresas. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class TitlesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper, val calendar: CompanyDirectory) {
    @Autowired
    lateinit var events: ApplicationEvents

    private val company = "titulos-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val writer = UUID.randomUUID()
    private lateinit var supplier: UUID
    private lateinit var customer: UUID
    private lateinit var expense: UUID
    private lateinit var revenue: UUID

    @BeforeEach fun companies() {
        db.createGroup(company)
        db.createAccount(company, "Financeiro", writer)
        val rights = Permission.entries.filter { it.module in setOf("payables", "receivables") }.toTypedArray()
        for (id in listOf(company, sibling)) {
            db.createCompany(id, company)
            db.join(id, writer, *rights)
        }
        supplier = db.addParty(company, "Papelaria", "supplier")
        customer = db.addParty(company, "Cliente", "customer")
        expense = db.addChartAccount(company, "expense", "Aluguel")
        revenue = db.addChartAccount(company, "revenue", "Vendas")
    }

    private fun call(
        method: HttpMethod,
        route: String,
        body: Map<String, Any?>? = null,
        company: String = this.company,
        by: UUID = writer,
    ) = mvc.request(method, "/api/companies/$company/$route") {
        with(Demo.token(by))
        header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
        if (body != null) {
            contentType = APPLICATION_JSON
            content = json.writeValueAsString(body)
        }
    }

    private fun post(route: String, body: Map<String, Any?>) = call(HttpMethod.POST, route, body)

    private fun put(route: String, body: Map<String, Any?>) = call(HttpMethod.PUT, route, body)

    private fun get(route: String) = call(HttpMethod.GET, route)

    private fun ResultActionsDsl.refuses(status: Int, error: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    private fun payable(vararg changes: Pair<String, Any?>) = mapOf(
        "requestId" to UUID.randomUUID(),
        "installments" to 1,
        "partyId" to supplier,
        "accountId" to expense,
        "description" to "Aluguel",
        "document" to "NF 10",
        "note" to null,
        "competence" to "2027-01",
        "dueDate" to "2027-01-31",
        "amount" to "100.00",
    ) + changes

    private fun receivable(vararg changes: Pair<String, Any?>) = payable("partyId" to customer, "accountId" to revenue, *changes)

    private fun edit(vararg changes: Pair<String, Any?>) = payable() - "requestId" - "installments" + ("revision" to 1) + changes

    private fun id(record: JsonNode): String = record["title"]["id"].stringValue()

    private fun issue(body: Map<String, Any?>, route: String = "payables") = id(post(route, body).body())

    private fun descriptions(query: String, route: String = "payables") =
        get("$route?$query").body()["items"].values().map { it["description"].stringValue() }

    private fun totals(query: String = "") =
        get("payables?$query").body()["totals"].let { listOf(it["count"].intValue().toString(), text(it, "amount"), text(it, "balance")) }

    private fun text(node: JsonNode, field: String) = node[field].stringValue()

    private fun count() = db.one("select count(*) from title where company_id=?", Int::class.java, company)

    /** O que o histórico diz do [title], na ordem, com quem fez. */
    private fun history(title: String) = db.queryForList(
        "select concat(action,' ',reason) from access_audit where company_id=? and target=? and actor=? order by id",
        String::class.java,
        company,
        "$company/$title",
        writer.toString(),
    )

    private fun facts() = events.stream(TitlesChanged::class.java).toList()

    private fun tree(value: Any) = json.valueToTree<JsonNode>(value)

    @Test fun aPlanIsIssuedReadAndEdited() {
        val request = payable("installments" to 3, "description" to " Aluguel ", "amount" to "100")
        val issued = post("payables", request).body()
        val expected = mapOf(
            "id" to id(issued),
            "installment" to 1,
            "installments" to 3,
            "party" to mapOf("id" to supplier, "name" to "Papelaria", "active" to true),
            "account" to mapOf("id" to expense, "code" to null, "name" to "Aluguel", "usable" to true),
            "description" to "Aluguel",
            "document" to "NF 10",
            "note" to null,
            "competence" to "2027-01",
            "dueDate" to "2027-01-31",
            "amount" to "33.33",
            "balance" to "33.33",
            "status" to "open",
            "overdue" to false,
            "cancellation" to null,
            "revision" to 1,
        )
        assertEquals(tree(expected), issued["title"])
        val dates = listOf("1 2027-01-31 33.33 open", "2 2027-02-28 33.33 open", "3 2027-03-31 33.34 open")
        fun installments(record: JsonNode) = record["installments"].values()
            .map { "${it["installment"].intValue()} ${text(it, "dueDate")} ${text(it, "amount")} ${text(it, "status")}" }
        assertEquals(dates, installments(issued))
        assertEquals(issued, get("payables/${id(issued)}").body())
        val second = text(issued["installments"][1], "id")
        val change = edit("partyId" to null, "note" to "Sala 2", "amount" to "40.00", "dueDate" to "2027-02-20")
        val edited = put("payables/$second", change).body()
        assertEquals(listOf("40.00", "40.00", "Sala 2"), listOf("amount", "balance", "note").map { text(edited["title"], it) })
        assertEquals(true to 2, edited["title"]["party"].isNull to edited["title"]["revision"].intValue())
        assertEquals(listOf(dates[0], "2 2027-02-20 40.00 open", dates[2]), installments(edited))
        assertEquals(edited, put("payables/$second", change).body())
        put("payables/$second", change + ("amount" to "41.00")).refuses(409, STALE)
        assertEquals(List(2) { TitlesChanged(CompanyId(company)) }, facts())
    }

    /** Quem perdeu a resposta reenvia depois que alguém já liquidou a primeira parcela: recebe as mesmas três. */
    @Test fun aLostAnswerIsRepeatedAfterASettlement() {
        val request = payable("installments" to 3)
        val issued = post("payables", request).body()
        db.update("update title set balance=0 where company_id=? and id=?", company, id(issued))
        val repeated = post("payables", request).body()
        fun ids(record: JsonNode) = record["installments"].values().map { text(it, "id") }
        assertEquals(ids(issued), ids(repeated))
        assertEquals(id(issued) to "settled", id(repeated) to text(repeated["title"], "status"))
        assertEquals(3 to 1, count() to facts().size)
    }

    @Test fun theSameRequestWithOtherDataConflicts() {
        val request = payable()
        issue(request)
        post("payables", request + ("amount" to "100.01")).refuses(409, STALE)
        post("receivables", receivable("requestId" to request["requestId"])).refuses(409, STALE)
        assertEquals(1, count())
    }

    @Test fun aPartyOrAnAccountOfAnotherCompanyIsRefused() {
        val foreignParty = db.addParty(sibling, "Papelaria", "supplier")
        val foreignAccount = db.addChartAccount(sibling, "expense", "Aluguel")
        val own = "payables/${issue(payable())}"
        val (noParty, noAccount) = "Escolha um parceiro ativo." to "Escolha uma conta ativa do plano."
        post("payables", payable("partyId" to foreignParty)).refuses(400, noParty)
        post("payables", payable("accountId" to foreignAccount)).refuses(400, noAccount)
        put(own, edit("partyId" to foreignParty)).refuses(400, noParty)
        put(own, edit("accountId" to foreignAccount)).refuses(400, noAccount)
        assertEquals(1, count())
    }

    @Test fun anInactivePartyStaysReadableAndIsRefusedInANewTitle() {
        val title = issue(payable())
        db.update("update party set active=false where company_id=? and id=?", company, supplier)
        db.update("update chart_account set active=false where company_id=? and id=?", company, expense)
        for (read in listOf(get("payables").body()["items"][0], get("payables/$title").body()["title"])) {
            assertEquals("Papelaria" to false, text(read["party"], "name") to read["party"]["active"].booleanValue())
            assertEquals("Aluguel" to false, text(read["account"], "name") to read["account"]["usable"].booleanValue())
        }
        post("payables", payable()).refuses(400, "Escolha um parceiro ativo.")
        post("payables", payable("partyId" to null)).refuses(400, "Escolha uma conta ativa do plano.")
        assertEquals("Mudou", text(put("payables/$title", edit("description" to "Mudou")).body()["title"], "description"))
    }

    /** O id da outra natureza e o de outra empresa não existem aqui, em nenhuma rota que aponta um título. */
    @Test fun aTitleOfTheOtherKindDoesNotExist() {
        val foreign = issue(receivable(), "receivables")
        val cancellation = mapOf("reason" to "Erro", "revision" to 1)
        for ((route, where) in listOf("payables" to company, "receivables" to sibling)) {
            call(HttpMethod.GET, "$route/$foreign", company = where).refuses(404, MISSING)
            call(HttpMethod.PUT, "$route/$foreign", edit(), where).refuses(404, MISSING)
            call(HttpMethod.POST, "$route/$foreign/cancellation", cancellation, where).refuses(404, MISSING)
        }
        assertEquals(0 to 1, get("payables").body()["items"].size() to get("receivables").body()["items"].size())
    }

    @Test fun whoOnlySeesReceivablesIsRefusedAtPayables() {
        val reader = db.createAccount(company)
        db.join(company, reader, Permission.RECEIVABLES_OPEN)
        val (payable, receivable) = issue(payable()) to issue(receivable(), "receivables")
        fun status(method: HttpMethod, route: String, body: Map<String, Any?>? = null) =
            call(method, route, body, by = reader).andReturn().response.status
        assertEquals(listOf(403, 403), listOf("payables", "payables/$payable").map { status(HttpMethod.GET, it) })
        assertEquals(listOf(200, 200), listOf("receivables", "receivables/$receivable").map { status(HttpMethod.GET, it) })
        assertEquals(403, status(HttpMethod.POST, "receivables", receivable()))
    }

    @Test fun theListFiltersAndTotals() {
        issue(payable("description" to "Luz", "dueDate" to "2020-01-10", "amount" to "10.00"))
        val settled = issue(payable("description" to "Água", "dueDate" to "2020-02-10", "amount" to "20.00"))
        db.update("update title set balance=0 where company_id=? and id=?", company, settled)
        val gone = issue(payable("description" to "Erro", "dueDate" to "2020-03-10", "amount" to "40.00"))
        post("payables/$gone/cancellation", mapOf("reason" to "Lançado em dobro", "revision" to 1)).body()
        val other = db.addChartAccount(company, "expense", "Frete")
        val later = payable("description" to "Frete", "document" to "CT-7", "dueDate" to "2090-04-10", "amount" to "80.00")
        issue(later + mapOf("partyId" to null, "accountId" to other))
        issue(receivable(), "receivables")
        val expected = mapOf(
            "" to listOf("Luz", "Água", "Erro", "Frete"),
            "overdue=false" to listOf("Luz", "Água", "Erro", "Frete"),
            "status=open" to listOf("Luz", "Frete"),
            "status=settled" to listOf("Água"),
            "status=cancelled" to listOf("Erro"),
            "overdue=true" to listOf("Luz"),
            "overdue=true&status=settled" to emptyList(),
            "search=agua" to listOf("Água"),
            "search=ct-7" to listOf("Frete"),
            "from=2020-02-10&until=2020-03-10" to listOf("Água", "Erro"),
            "from=2020-03-11" to listOf("Frete"),
            "until=2020-01-10" to listOf("Luz"),
            "party=$supplier" to listOf("Luz", "Água", "Erro"),
            "account=$other" to listOf("Frete"),
        )
        for ((query, found) in expected) assertEquals(found, descriptions(query), query)
        assertEquals(listOf("4", "110.00", "90.00"), totals())
        assertEquals(listOf("1", "0.00", "0.00"), totals("status=cancelled"))
        assertEquals(listOf("0", "0.00", "0.00"), totals("search=nada"))
        get("payables?status=late").refuses(400, "Situação desconhecida.")
        get("payables?after=x").refuses(400, "Página inválida.")
        for (bad in listOf("from=10/02/2020", "until=10/02/2020", "party=x", "overdue=talvez")) {
            get("payables?$bad").refuses(400, "Dados inválidos.")
        }
    }

    @Test fun thePagesCoverEveryTitleOnce() {
        repeat(101) { issue(payable("description" to "Título $it", "amount" to "1.00")) }
        // Depois do vencimento em que a primeira página para: o id destes não segue o do último dela.
        repeat(5) { issue(payable("description" to "Depois $it", "dueDate" to "2027-02-0${it + 1}", "amount" to "1.00")) }
        val first = get("payables").body()
        val second = get("payables?after=${text(first, "next")}").body()
        assertEquals(listOf(100, 6), listOf(first, second).map { it["items"].size() })
        assertEquals(106, listOf(first, second).flatMap { it["items"].values() }.map { text(it, "id") }.toSet().size)
        assertEquals(true, second["next"].isNull)
        for (page in listOf(first, second)) assertEquals("106.00", text(page["totals"], "amount"))
    }

    /** Entre as duas empresas são sempre dias diferentes: o que vence hoje numa já venceu na outra. */
    @Test fun overdueFollowsTheDayOfTheCompany() {
        val (early, late) = listOf("Pacific/Kiritimati" to company, "Pacific/Pago_Pago" to sibling).map { (zone, id) ->
            db.update("update company set time_zone=? where id=?", zone, id)
            id
        }
        val today = calendar.today(CompanyId(late)).toString()
        val account = db.addChartAccount(late, "expense", "Aluguel")
        val overdue = listOf(early to expense, late to account).map { (where, chosen) ->
            val body = payable("partyId" to null, "accountId" to chosen, "dueDate" to today)
            val title = call(HttpMethod.POST, "payables", body, where).body()["title"]
            title["overdue"].booleanValue() to call(HttpMethod.GET, "payables?overdue=true", company = where).body()["items"].size()
        }
        assertEquals(listOf(true to 1, false to 0), overdue)
    }

    @Test fun cancellingTwiceEntersTheHistoryOnce() {
        val title = issue(payable())
        val cancellation = mapOf("reason" to " Lançado em dobro ", "revision" to 1)
        val cancelled = post("payables/$title/cancellation", cancellation).body()
        val said = listOf("status", "cancellation", "amount").map { text(cancelled["title"], it) }
        assertEquals(listOf("cancelled", "Lançado em dobro", "100.00"), said)
        assertEquals(cancelled, post("payables/$title/cancellation", cancellation).body())
        assertEquals(listOf("titles.issue Revisão 1", "titles.cancel Revisão 2"), history(title))
        assertEquals(2, facts().size)
        post("payables/$title/cancellation", cancellation + ("reason" to "Outro")).refuses(409, GONE)
        put("payables/$title", edit("revision" to 2)).refuses(409, GONE)
    }

    /** Uma linha por pedido: a do parcelamento fica na primeira parcela e diz quantas são, e a do valor mudado, o de antes e o novo. */
    @Test fun issuingAndEditingEnterTheHistoryOnce() {
        val (single, plan) = payable() to payable("installments" to 3)
        val title = issue(single)
        val first = post("payables", plan).body()
        for (request in listOf(single, plan)) post("payables", request).body()
        val change = edit("amount" to "90.00")
        repeat(2) { put("payables/$title", change).body() }
        val lines = listOf("titles.issue Revisão 1", "titles.edit amount=100.00 → 90.00")
        assertEquals(lines, history(title))
        put("payables/$title", change + mapOf("note" to "Sala 2", "revision" to 2)).body()
        assertEquals(lines + "titles.edit Revisão 3", history(title))
        val installments = first["installments"].values().map { history(text(it, "id")) }
        assertEquals(listOf(listOf("titles.issue 3 parcelas"), emptyList(), emptyList()), installments)
    }

    @Test fun aRefusedIssueOrEditLeavesNoHistory() {
        val title = issue(payable())
        val foreign = db.addParty(sibling, "Papelaria", "supplier")
        post("payables", payable("partyId" to foreign)).refuses(400, "Escolha um parceiro ativo.")
        put("payables/$title", edit("partyId" to foreign)).refuses(400, "Escolha um parceiro ativo.")
        put("payables/$title", edit("revision" to 2)).refuses(409, STALE)
        val lines = db.one("select count(*) from access_audit where company_id=?", Int::class.java, company)
        assertEquals(1 to listOf("titles.issue Revisão 1"), lines to history(title))
    }

    /** O título que mudou depois de lido não se cancela às cegas. */
    @Test fun aCancellationOfAnotherRevisionIsRefused() {
        val title = issue(payable())
        put("payables/$title", edit("amount" to "90.00")).body()
        post("payables/$title/cancellation", mapOf("reason" to "Erro", "revision" to 1)).refuses(409, STALE)
        assertEquals("open", text(get("payables/$title").body()["title"], "status"))
    }
}

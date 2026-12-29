package finance

import finance.access.api.Permission
import finance.chart.api.ChartChanged
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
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

/** O plano de contas pela rota. Cada teste abre um grupo com duas empresas, e a mesma pessoa escreve nas duas. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class ChartRoutesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val company = "plano-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val writer = UUID.randomUUID()

    @BeforeEach fun companies() {
        db.createGroup(company)
        db.createAccount(company, "Cadastro", writer)
        for (id in listOf(company, sibling)) {
            db.createCompany(id, company)
            db.join(id, writer, Permission.CHART_OPEN, Permission.CHART_WRITE)
        }
    }

    private fun call(
        method: HttpMethod,
        route: String,
        body: Map<String, Any?>? = null,
        company: String = this.company,
        by: UUID = writer,
    ) = mvc.request(method, "/api/companies/$company/chart$route") {
        with(Demo.token(by))
        if (body != null) {
            contentType = APPLICATION_JSON
            content = json.writeValueAsString(body)
        }
    }

    private fun post(route: String, body: Map<String, Any?>, company: String = this.company) = call(HttpMethod.POST, route, body, company)

    private fun put(route: String, body: Map<String, Any?>, company: String = this.company) = call(HttpMethod.PUT, route, body, company)

    private fun tree(company: String = this.company) = call(HttpMethod.GET, "", company = company).body()["groups"]

    private fun ResultActionsDsl.refuses(status: Int, error: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    private fun group(name: String, nature: String = "expense") =
        mapOf("requestId" to UUID.randomUUID(), "nature" to nature, "name" to name)

    private fun account(group: JsonNode, name: String, code: String? = null) =
        mapOf("requestId" to UUID.randomUUID(), "groupId" to id(group), "code" to code, "name" to name)

    private fun edited(name: String, active: Boolean = true, revision: Int = 1) =
        mapOf("name" to name, "active" to active, "revision" to revision)

    private fun edited(group: JsonNode, name: String, code: String? = null, active: Boolean = true, revision: Int = 1) =
        edited(name, active, revision) + mapOf("groupId" to id(group), "code" to code)

    private fun id(record: JsonNode) = record["id"].stringValue()

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    /** Na ordem da rota: a natureza, o nome do grupo, o código (as sem código no fim) e o nome; os inativos vêm junto. */
    @Test fun theTreeIsRegisteredReadAndEdited() {
        val expenses = post("/groups", group(" Despesas ")).body()
        assertEquals(
            json.valueToTree<JsonNode>(
                mapOf("id" to id(expenses), "nature" to "expense", "name" to "Despesas", "active" to true, "revision" to 1),
            ),
            expenses,
        )
        val revenue = post("/groups", group("Vendas", "revenue")).body()
        val water = post("/accounts", account(expenses, "Água")).body()
        val rent = post("/accounts", account(expenses, "Aluguel", " alu-1 ")).body()
        val first = mapOf(
            "id" to id(rent),
            "groupId" to id(expenses),
            "code" to "ALU-1",
            "name" to "Aluguel",
            "active" to true,
            "revision" to 1,
        )
        assertEquals(json.valueToTree<JsonNode>(first), rent)
        val tax = post("/accounts", account(expenses, "Impostos")).body()
        val closed = put("/accounts/${id(water)}", edited(expenses, "Água", active = false)).body()
        assertEquals(
            json.valueToTree<JsonNode>(
                first + mapOf("id" to id(water), "code" to null, "name" to "Água", "active" to false, "revision" to 2),
            ),
            closed,
        )
        fun expected(expenses: JsonNode) = json.valueToTree<JsonNode>(
            listOf(
                mapOf("group" to revenue, "accounts" to emptyList<Any>()),
                mapOf("group" to expenses, "accounts" to listOf(rent, closed, tax)),
            ),
        )
        assertEquals(expected(expenses), tree())
        val renamed = put("/groups/${id(expenses)}", edited("Despesas fixas", active = false)).body()
        assertEquals(listOf("Despesas fixas", "expense"), listOf("name", "nature").map { renamed[it].stringValue() })
        assertEquals(false to 2, renamed["active"].booleanValue() to renamed["revision"].intValue())
        assertEquals(expected(renamed), tree())
        assertEquals(emptyList<JsonNode>(), tree(sibling).values().toList())
    }

    /** O reenvio devolve o primeiro resultado sem gravar nem avisar de novo; com outros dados, é outro cadastro. */
    @Test fun aRepeatedRequestReturnsTheFirstResult(events: ApplicationEvents) {
        fun facts() = events.stream(ChartChanged::class.java).toList()
        val newGroup = group("Despesas")
        val group = post("/groups", newGroup).body()
        assertEquals(group, post("/groups", newGroup).body())
        post("/groups", newGroup + ("name" to "Outro")).refuses(409, STALE)
        val newAccount = account(group, "Aluguel", "ALU")
        val account = post("/accounts", newAccount).body()
        assertEquals(account, post("/accounts", newAccount).body())
        post("/accounts", newAccount + ("name" to "Outra")).refuses(409, STALE)
        assertEquals(listOf(1, 1), listOf(count("chart_group"), count("chart_account")))
        assertEquals(List(2) { ChartChanged(CompanyId(company)) }, facts())

        val groupEdit = edited("Despesas fixas", active = false)
        val savedGroup = put("/groups/${id(group)}", groupEdit).body()
        assertEquals(savedGroup, put("/groups/${id(group)}", groupEdit).body())
        put("/groups/${id(group)}", groupEdit + ("active" to true)).refuses(409, STALE)
        val accountEdit = edited(group, "Aluguel da loja", "ALU")
        val savedAccount = put("/accounts/${id(account)}", accountEdit).body()
        assertEquals(savedAccount, put("/accounts/${id(account)}", accountEdit).body())
        put("/accounts/${id(account)}", accountEdit + ("code" to null)).refuses(409, STALE)
        assertEquals(4, facts().size)
        // Repetir a criação depois da edição a desfaria em silêncio.
        post("/groups", newGroup).refuses(409, STALE)
        post("/accounts", newAccount).refuses(409, STALE)
    }

    private fun history(record: JsonNode) = db.queryForList(
        "select concat(action,' ',reason) from access_audit where company_id=? and target=? and actor=? order by id",
        String::class.java,
        company,
        "$company/${id(record)}",
        writer.toString(),
    )

    /** O histórico diz quem inativou o quê, uma vez só. Editar e reativar não entram, como nos parceiros. */
    @Test fun onlyTheDeactivationEntersTheHistory() {
        val group = post("/groups", group("Despesas")).body()
        val account = post("/accounts", account(group, "Aluguel")).body()
        fun change(route: String, body: Map<String, Any?>) {
            put(route, body + ("revision" to 1)).body()
            repeat(2) { put(route, body + mapOf("active" to false, "revision" to 2)).body() }
            put(route, body + mapOf("name" to "Antigo", "active" to false, "revision" to 3)).body()
            put(route, body + mapOf("name" to "Antigo", "revision" to 4)).body()
        }
        change("/accounts/${id(account)}", edited(group, "Aluguel da loja"))
        change("/groups/${id(group)}", edited("Despesas fixas"))
        assertEquals(listOf("chart.account.deactivate Revisão 3"), history(account))
        assertEquals(listOf("chart.group.deactivate Revisão 3"), history(group))
    }

    /** A chave é a empresa com o id: nem um id repetido em outra empresa mistura os dois planos. */
    @Test fun theSameIdInAnotherCompanyIsAnotherAccount() {
        val group = post("/groups", group("Despesas")).body()
        val account = post("/accounts", account(group, "Aluguel", "ALU")).body()
        for ((route, body) in listOf(
            "/groups/${id(group)}" to edited("Invadido"),
            "/accounts/${id(account)}" to edited(group, "Invadida"),
        )) {
            val missing = if (route.startsWith("/groups")) "Grupo não encontrado." else "Conta não encontrada."
            put(route, body, sibling).refuses(404, missing)
        }
        post("/accounts", account(group, "Invadida"), sibling).refuses(400, "Escolha um grupo ativo.")
        val (groupId, accountId) = listOf(group, account).map { UUID.fromString(id(it)) }
        db.update(
            "insert into chart_group(company_id,id,nature,name,active,revision,request_id) values(?,?,'expense','Despesas',true,1,?)",
            sibling,
            groupId,
            UUID.randomUUID(),
        )
        db.update(
            """insert into chart_account(company_id,id,group_id,code,name,active,revision,request_id)
                values(?,?,?,'ALU','Aluguel',true,1,?)""",
            sibling,
            accountId,
            groupId,
            UUID.randomUUID(),
        )
        val other = tree(sibling)
        assertEquals(tree(), other)
        put("/groups/$groupId", edited("Despesas fixas")).body()
        put("/accounts/$accountId", edited(group, "Aluguel da loja")).body()
        assertEquals(other, tree(sibling))
        assertEquals("Aluguel da loja", tree().single()["accounts"].single()["name"].stringValue())
    }

    @Test fun whoOnlyReadsDoesNotWrite() {
        val group = post("/groups", group("Despesas")).body()
        val account = post("/accounts", account(group, "Aluguel")).body()
        val reader = db.createAccount(company).also { db.join(company, it, Permission.CHART_OPEN) }
        val before = call(HttpMethod.GET, "", by = reader).body()["groups"]
        assertEquals(tree(), before)
        for ((method, route, body) in listOf(
            Triple(HttpMethod.POST, "/groups", group("Outro")),
            Triple(HttpMethod.PUT, "/groups/${id(group)}", edited("Outro")),
            Triple(HttpMethod.POST, "/accounts", account(group, "Outra")),
            Triple(HttpMethod.PUT, "/accounts/${id(account)}", edited(group, "Outra")),
        )) {
            call(method, route, body, by = reader).andExpect { status { isForbidden() } }
        }
        assertEquals(before, tree())
        val stranger = db.createAccount(company).also { db.join(company, it) }
        call(HttpMethod.GET, "", by = stranger).andExpect { status { isForbidden() } }
    }

    @Test fun refusalsSayWhatToFix() {
        val group = post("/groups", group("Despesas")).body()
        val revenue = post("/groups", group("Vendas", "revenue")).body()
        val account = post("/accounts", account(group, "Aluguel", "ALU")).body()
        post("/groups", group("")).refuses(400, "Informe um nome de até 160 caracteres.")
        for (body in listOf(group("Outro", "lucro"), group("Outro") - "nature")) post("/groups", body).refuses(400, "Dados inválidos.")
        post("/groups", group("DESPESAS")).refuses(409, "Já existe um grupo com este nome.")
        post("/accounts", account(group, "aluguél")).refuses(409, "Já existe uma conta com este nome neste grupo.")
        post("/accounts", account(revenue, "Balcão", "alu")).refuses(409, "Já existe uma conta com este código.")
        post("/accounts", account(group, "Água", "a_b"))
            .refuses(400, "Informe um código de até 20 letras, números, pontos ou hífens.")
        put("/accounts/${id(account)}", edited(revenue, "Aluguel")).refuses(400, "A conta só muda para um grupo da mesma natureza.")
        put("/groups/${id(revenue)}", edited("Vendas", active = false)).body()
        post("/accounts", account(revenue, "Balcão")).refuses(400, "Escolha um grupo ativo.")
        put("/groups/${UUID.randomUUID()}", edited("Despesas")).refuses(404, "Grupo não encontrado.")
        put("/accounts/${UUID.randomUUID()}", edited(group, "Aluguel")).refuses(404, "Conta não encontrada.")
    }
}

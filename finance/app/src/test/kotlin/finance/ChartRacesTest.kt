package finance

import finance.access.api.Permission
import finance.harness.Command
import finance.harness.Races
import finance.harness.raceAnswers
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Cada comando do plano de contas corre contra uma repetição ou um rival. Cada teste abre um grupo e uma empresa só seus e grava de
 * verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChartRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val writer = UUID.randomUUID()
    private val company = "corrida-$writer"
    private val path = "/api/companies/$company/chart"
    private val group = UUID.randomUUID()
    private val account = UUID.randomUUID()

    @BeforeEach fun chart() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Cadastro", writer)
        db.join(company, writer, Permission.CHART_OPEN, Permission.CHART_WRITE)
        db.update(
            "insert into chart_group(company_id,id,nature,name,active,revision,request_id) values(?,?,'expense','Despesas',true,1,?)",
            company,
            group,
            UUID.randomUUID(),
        )
        db.update(
            "insert into chart_account(company_id,id,group_id,name,active,revision,request_id) values(?,?,?,'Aluguel',true,1,?)",
            company,
            account,
            group,
            UUID.randomUUID(),
        )
    }

    private fun command(method: HttpMethod, route: String, body: Map<String, Any?>) =
        Command(method, path + route, json.writeValueAsString(body))

    private fun newGroup(name: String) =
        command(HttpMethod.POST, "/groups", mapOf("requestId" to UUID.randomUUID(), "nature" to "revenue", "name" to name))

    private fun newAccount(name: String) = command(
        HttpMethod.POST,
        "/accounts",
        mapOf("requestId" to UUID.randomUUID(), "groupId" to group, "code" to null, "name" to name),
    )

    /** O status e a mensagem, ou o nome gravado, de cada resposta, com a que deu certo primeiro. */
    private fun answers(vararg commands: Command) = mvc.raceAnswers(Demo.token(writer), *commands).sortedBy { it.status }
        .map { it.status to json.readTree(it.getContentAsString(Charsets.UTF_8)) }

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    /** O mesmo pedido enviado duas vezes ao mesmo tempo, como em dois cliques, cria um registro só, e os dois recebem ele. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/chart/groups", "POST /api/companies/{company}/chart/accounts")
    fun oneRequestSentTwiceLeavesOneRecord() {
        for (request in listOf(newGroup("Vendas"), newAccount("Água"))) {
            val (first, second) = answers(request, request)
            assertEquals(200 to 200, first.first to second.first, NO_LOCK)
            assertEquals(first.second, second.second)
        }
        assertEquals(listOf(2, 2), listOf(count("chart_group"), count("chart_account")))
    }

    /** O segundo espera o primeiro gravar e recebe a recusa da regra, e não a da chave única do banco. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/chart/groups", "POST /api/companies/{company}/chart/accounts")
    fun twoRecordsWithOneNameLeaveOne() {
        for ((rivals, message) in listOf(
            arrayOf(newGroup("Vendas"), newGroup("VENDAS")) to "Já existe um grupo com este nome.",
            arrayOf(newAccount("Água"), newAccount("agua")) to "Já existe uma conta com este nome neste grupo.",
        )) {
            val (saved, refused) = answers(*rivals)
            assertEquals(200, saved.first)
            assertEquals(409 to message, refused.first to refused.second["error"]?.stringValue(), NO_LOCK)
        }
        assertEquals(listOf(2, 2), listOf(count("chart_group"), count("chart_account")))
    }

    /** Duas pessoas editam o que leram juntas: uma grava, e a outra é avisada em vez de desfazer a edição da primeira. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/chart/groups/{id}", "PUT /api/companies/{company}/chart/accounts/{id}")
    fun twoEditsOfOneRevisionLeaveOne() {
        fun edit(route: String, name: String, vararg more: Pair<String, Any?>) =
            command(HttpMethod.PUT, route, mapOf("name" to name, "active" to true, "revision" to 1) + more)
        fun groupEdit(name: String) = edit("/groups/$group", name)
        fun accountEdit(name: String) = edit("/accounts/$account", name, "groupId" to group, "code" to null)
        for ((table, rivals) in mapOf(
            "chart_group" to arrayOf(groupEdit("A"), groupEdit("B")),
            "chart_account" to arrayOf(accountEdit("A"), accountEdit("B")),
        )) {
            val (saved, refused) = answers(*rivals)
            assertEquals(200, saved.first)
            val refusal = refused.first to refused.second["error"]?.stringValue()
            assertEquals(409 to "Este cadastro mudou; recarregue antes de salvar.", refusal, NO_LOCK)
            val stored = db.one("select concat(name,' ',revision) from $table where company_id=?", String::class.java, company)
            assertEquals(saved.second["name"].stringValue() + " 2", stored)
        }
    }

    private companion object {
        const val NO_LOCK = "o segundo pedido não esperou o primeiro: o comando trava a empresa com `companies.lock` antes de ler"
    }
}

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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Cada comando de título corre contra uma repetição ou um rival, nas duas naturezas. Cada teste abre um grupo e uma empresa só seus e
 * grava de verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TitleRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val writer = UUID.randomUUID()
    private val company = "corrida-$writer"
    private lateinit var kinds: List<Kind>

    /** Uma natureza: o começo da rota dela e o que um título dela cita. */
    private class Kind(val route: String, val role: String, val party: UUID, val account: UUID)

    private fun kind(route: String, role: String, nature: String, name: String) =
        Kind(route, role, db.addParty(company, name, role), db.addChartAccount(company, nature, name))

    @BeforeEach fun company() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Financeiro", writer)
        db.join(company, writer, *Permission.entries.filter { it.module in MODULES }.toTypedArray())
        kinds = kinds("Título")
    }

    private fun kinds(name: String) =
        listOf(kind("payables", "supplier", "expense", name), kind("receivables", "customer", "revenue", name))

    private fun command(method: HttpMethod, route: String, body: Map<String, Any?>) =
        Command(method, "/api/companies/$company/$route", json.writeValueAsString(body))

    private fun title(kind: Kind, description: String) = mapOf(
        "partyId" to kind.party,
        "accountId" to kind.account,
        "description" to description,
        "document" to null,
        "note" to null,
        "competence" to "2027-01",
        "dueDate" to "2027-01-31",
        "amount" to "100.00",
    )

    private fun issue(kind: Kind) =
        command(HttpMethod.POST, kind.route, title(kind, "Título") + mapOf("requestId" to UUID.randomUUID(), "installments" to 3))

    private fun edit(kind: Kind, id: String, description: String) =
        command(HttpMethod.PUT, "${kind.route}/$id", title(kind, description) + ("revision" to 1))

    private fun cancel(kind: Kind, id: String) =
        command(HttpMethod.POST, "${kind.route}/$id/cancellation", mapOf("reason" to "Erro", "revision" to 1))

    /** O status e o corpo de cada resposta, com a que deu certo primeiro. */
    private fun answers(vararg commands: Command): List<Pair<Int, JsonNode>> =
        mvc.raceAnswers(Demo.token(writer), *commands).sortedBy { it.status }
            .map { it.status to json.readTree(it.getContentAsString(Charsets.UTF_8)) }

    private fun issued(kind: Kind) = answers(issue(kind)).single().second["title"]["id"].stringValue()

    private fun refusal(answer: Pair<Int, JsonNode>) = answer.first to answer.second["error"]?.stringValue()

    private fun stored(id: String) = db.one(
        "select concat_ws(' ',description,cancellation_reason,revision) from title where company_id=? and id=?",
        String::class.java,
        company,
        id,
    )

    /** O mesmo lançamento enviado duas vezes ao mesmo tempo, como em dois cliques, grava uma vez só, e os dois recebem as mesmas parcelas. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/payables", "POST /api/companies/{company}/receivables")
    fun oneRequestSentTwiceIssuesOnce() {
        for (kind in kinds) {
            val request = issue(kind)
            val (first, second) = answers(request, request)
            assertEquals(200 to 200, first.first to second.first, NO_LOCK)
            assertEquals(first.second, second.second)
        }
        assertEquals(6, db.one("select count(*) from title where company_id=?", Int::class.java, company))
    }

    /** Duas pessoas editam o que leram juntas: uma grava, e a outra é avisada em vez de desfazer a edição da primeira. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/payables/{id}", "PUT /api/companies/{company}/receivables/{id}")
    fun twoEditsOfOneRevisionLeaveOne() {
        for (kind in kinds) {
            val id = issued(kind)
            val (saved, refused) = answers(edit(kind, id, "A"), edit(kind, id, "B"))
            assertEquals(200, saved.first)
            assertEquals(409 to STALE, refusal(refused), NO_LOCK)
            assertEquals(saved.second["title"]["description"].stringValue() + " 2", stored(id))
        }
    }

    /** Quem chega primeiro vence: o título fica editado e em aberto, ou cancelado como estava. */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/payables/{id}/cancellation",
        "POST /api/companies/{company}/receivables/{id}/cancellation",
        "PUT /api/companies/{company}/payables/{id}",
        "PUT /api/companies/{company}/receivables/{id}",
    )
    fun aCancellationAndAnEditNeverBothHold() {
        for (kind in kinds + kinds) {
            val id = issued(kind)
            val (saved, refused) = answers(cancel(kind, id), edit(kind, id, "Editado"))
            assertEquals(200, saved.first)
            val cancelled = saved.second["title"]["status"].stringValue() == "cancelled"
            assertEquals(409 to if (cancelled) "Este título foi cancelado." else STALE, refusal(refused), NO_LOCK)
            assertEquals(if (cancelled) "Título Erro 2" else "Editado 2", stored(id))
        }
    }

    private fun deactivateParty(kind: Kind) = command(
        HttpMethod.PUT,
        "parties/${kind.party}",
        mapOf("name" to "Inativo", "roles" to listOf(kind.role), "active" to false, "revision" to 1) +
            listOf("document", "email", "phone", "address").associateWith { null },
    )

    private fun deactivateAccount(kind: Kind) = command(
        HttpMethod.PUT,
        "chart/accounts/${kind.account}",
        mapOf(
            "groupId" to db.one("select group_id from chart_account where id=?", UUID::class.java, kind.account),
            "code" to null,
            "name" to "Inativa",
            "active" to false,
            "revision" to 1,
        ),
    )

    /**
     * Quem chega primeiro vence: o lançamento é recusado, ou já estava gravado quando o parceiro ou a conta deixou de valer. A ordem das
     * duas gravações é a do histórico.
     */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/payables",
        "POST /api/companies/{company}/receivables",
        "PUT /api/companies/{company}/parties/{id}",
        "PUT /api/companies/{company}/chart/accounts/{id}",
    )
    fun noTitleIsIssuedToAnInactivePartyOrAccount() {
        val rivals = listOf(
            Triple(::deactivateParty, "parties.deactivate", "Escolha um parceiro ativo."),
            Triple(::deactivateAccount, "chart.account.deactivate", "Escolha uma conta ativa do plano."),
        )
        for ((deactivate, action, refusal) in rivals + rivals) {
            for (kind in kinds("$action ${UUID.randomUUID()}")) {
                val last = db.one("select coalesce(max(id),0) from access_audit", Long::class.java)
                val (closed, issued) = mvc.raceAnswers(Demo.token(writer), deactivate(kind), issue(kind))
                assertEquals(200, closed.status)
                val lines = db.queryForList(
                    "select action from access_audit where company_id=? and id>? order by id",
                    String::class.java,
                    company,
                    last,
                )
                if (issued.status == 200) {
                    assertEquals(listOf("titles.issue", action), lines, NO_LOCK)
                } else {
                    val error = json.readTree(issued.getContentAsString(Charsets.UTF_8))["error"].stringValue()
                    assertEquals(Triple(400, refusal, listOf(action)), Triple(issued.status, error, lines))
                }
            }
        }
    }

    private companion object {
        val MODULES = setOf("payables", "receivables", "parties", "chart")
        const val STALE = "Este cadastro mudou; recarregue antes de salvar."
        const val NO_LOCK = "o segundo pedido não esperou o primeiro: o comando trava a empresa com `companies.lock` antes de ler"
    }
}

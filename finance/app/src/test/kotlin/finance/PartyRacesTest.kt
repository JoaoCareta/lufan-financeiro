package finance

import finance.access.api.Permission
import finance.harness.Command
import finance.harness.Races
import finance.harness.race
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
 * Cada comando de parceiro corre contra uma repetição ou um rival. Cada teste abre um grupo e uma empresa só seus e grava de
 * verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PartyRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val writer = UUID.randomUUID()
    private val company = "corrida-$writer"
    private val path = "/api/companies/$company/parties"
    private val form = mapOf("name" to "Papelaria", "roles" to listOf("customer", "supplier"), "document" to "11222333000181")

    /** O que a edição leva além do cadastro. */
    private val whole = mapOf("email" to null, "phone" to null, "address" to null, "active" to true, "revision" to 1)

    @BeforeEach fun company() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Cadastro", writer)
        db.join(company, writer, Permission.PARTIES_OPEN, Permission.PARTIES_WRITE, Permission.PARTIES_CONTACTS)
    }

    private fun posting(vararg changes: Pair<String, Any?>) =
        Command(HttpMethod.POST, path, json.writeValueAsString(form + ("requestId" to UUID.randomUUID()) + changes))

    private fun putting(id: UUID, vararg changes: Pair<String, Any?>) =
        Command(HttpMethod.PUT, "$path/$id", json.writeValueAsString(form + whole + changes))

    private fun race(vararg commands: Command) = mvc.race(Demo.token(writer), *commands)

    private fun answers(vararg commands: Command) = mvc.raceAnswers(Demo.token(writer), *commands)
        .sortedBy { it.status }.map { it.status to json.readTree(it.getContentAsString(Charsets.UTF_8)) }

    private fun registered() = db.queryForList("select id from party where company_id=?", UUID::class.java, company).filterNotNull()

    /** O mesmo pedido enviado duas vezes ao mesmo tempo, como em dois cliques, deixa um parceiro só, e os dois recebem ele. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/parties")
    fun oneRequestSentTwiceLeavesOneParty() {
        val request = posting()
        val (first, second) = answers(request, request)
        assertEquals(200 to 200, first.first to second.first, NO_LOCK)
        assertEquals(first.second, second.second)
        assertEquals(1, registered().size)
        assertEquals(2, db.one("select count(*) from party_role where company_id=?", Int::class.java, company))
    }

    /** O segundo espera o primeiro gravar e recebe a recusa da regra, e não a da chave única do banco. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/parties")
    fun twoPartiesWithOneDocumentLeaveOne() {
        val (saved, refused) = answers(posting("name" to "A"), posting("name" to "B"))
        assertEquals(200, saved.first)
        assertEquals(409 to "Já existe um parceiro com este documento.", refused.first to refused.second["error"]?.stringValue(), NO_LOCK)
        assertEquals(listOf(saved.second["id"].stringValue()), registered().map { it.toString() })
    }

    /** Duas pessoas editam o que leram juntas: uma grava, e a outra é avisada em vez de desfazer a edição da primeira. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/parties/{id}")
    fun twoEditsOfOneRevisionLeaveOne() {
        assertEquals(listOf(200), race(posting()))
        val id = registered().single()
        val (saved, refused) = answers(putting(id, "name" to "A"), putting(id, "name" to "B"))
        assertEquals(200, saved.first)
        assertEquals(409 to "Este cadastro mudou; recarregue antes de salvar.", refused.first to refused.second["error"]?.stringValue())
        val stored = db.one("select concat(name,' ',revision) from party where company_id=? and id=?", String::class.java, company, id)
        assertEquals(saved.second["name"].stringValue() + " 2", stored)
    }

    private companion object {
        const val NO_LOCK = "o segundo pedido não esperou o primeiro: o comando trava a empresa com `companies.lock` antes de ler"
    }
}

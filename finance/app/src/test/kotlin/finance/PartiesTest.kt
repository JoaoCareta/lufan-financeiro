package finance

import finance.access.api.Permission
import finance.parties.api.PartiesChanged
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
private const val DUPLICATE = "Já existe um parceiro com este documento."
private const val MISSING = "Parceiro não encontrado."
private const val CNPJ = "11222333000181"
private const val CPF = "52998224725"

/** O cadastro de parceiros pela rota. Cada teste abre um grupo com duas empresas, e a mesma pessoa escreve nas duas. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class PartiesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val company = "parceiros-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val writer = UUID.randomUUID()

    @BeforeEach fun companies() {
        db.createGroup(company)
        db.createAccount(company, "Cadastro", writer)
        for (id in listOf(company, sibling)) {
            db.createCompany(id, company)
            db.join(id, writer, Permission.PARTIES_OPEN, Permission.PARTIES_WRITE, Permission.PARTIES_CONTACTS)
        }
    }

    private fun path(company: String) = "/api/companies/$company/parties"

    private fun call(method: HttpMethod, url: String, body: Map<String, Any?>? = null) = mvc.request(method, url) {
        with(Demo.token(writer))
        if (body != null) {
            contentType = APPLICATION_JSON
            content = json.writeValueAsString(body)
        }
    }

    private fun get(query: String = "", company: String = this.company) = call(HttpMethod.GET, path(company) + query)
    private fun post(body: Map<String, Any?>, company: String = this.company) = call(HttpMethod.POST, path(company), body)
    private fun put(id: String, body: Map<String, Any?>, company: String = this.company) =
        call(HttpMethod.PUT, "${path(company)}/$id", body)

    private fun ResultActionsDsl.refuses(status: Int, error: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    /** Um parceiro novo, com [changes] por cima. */
    private fun party(name: String, vararg changes: Pair<String, Any?>) =
        mapOf("requestId" to UUID.randomUUID(), "name" to name, "roles" to listOf("supplier")) + changes

    /** A edição de quem leu a primeira revisão, com [changes] por cima. */
    private fun edit(name: String, vararg changes: Pair<String, Any?>) =
        listOf("document", "email", "phone", "address").associateWith { null } +
            mapOf("name" to name, "roles" to listOf("supplier"), "active" to true, "revision" to 1) + changes

    private fun register(name: String, vararg changes: Pair<String, Any?>, company: String = this.company): String =
        post(party(name, *changes), company).body()["id"].stringValue()

    private fun names(query: String = "", company: String = this.company) =
        get(query, company).body()["items"].values().map { it["name"].stringValue() }

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    @Test fun aPartyIsRegisteredReadAndEdited() {
        val contacts = mapOf("email" to " contato@papelaria.example ", "phone" to "(11) 5555-0100", "address" to "Rua das Flores, 10")
        val saved = post(
            party(" Papelaria Central ", "document" to "11.222.333/0001-81") + contacts + ("roles" to listOf("supplier", "customer")),
        )
            .body()
        val id = saved["id"].stringValue()
        val first = mapOf(
            "id" to id, "name" to "Papelaria Central", "roles" to listOf("customer", "supplier"), "document" to CNPJ,
            "email" to "contato@papelaria.example", "phone" to "(11) 5555-0100", "address" to "Rua das Flores, 10",
            "active" to true, "revision" to 1,
        )
        assertEquals(json.valueToTree<JsonNode>(first), saved)
        assertEquals(saved, get("/$id").body())
        val edited = put(id, edit("Papelaria do Centro", "roles" to listOf("employee"), "document" to " ", "phone" to "")).body()
        val second = first + mapOf("name" to "Papelaria do Centro", "roles" to listOf("employee"), "revision" to 2) +
            listOf("document", "email", "phone", "address").associateWith { null }
        assertEquals(json.valueToTree<JsonNode>(second), edited)
        assertEquals(edited, get("/$id").body())
        assertEquals(edited, get().body()["items"].single())
        put(id, edit("Atrasada")).refuses(409, STALE)
        assertEquals(edited, get("/$id").body())
    }

    private fun history() = db.queryForList(
        "select concat(action,' ',target,' ',result,' ',reason) from access_audit where company_id=? order by id",
        String::class.java,
        company,
    )

    /** O histórico diz quem inativou qual cadastro, sem o nome nem o documento, que podem ser de uma pessoa. */
    @Test fun onlyTheDeactivationEntersTheHistory() {
        val id = register("Ana Souza", "document" to CPF)
        put(id, edit("Ana Souza", "document" to CPF)).body()
        assertEquals(emptyList<String>(), history())
        assertEquals(false, put(id, edit("Ana Souza", "active" to false, "revision" to 2)).body()["active"].booleanValue())
        val line = "parties.deactivate $company/$id allowed Revisão 3"
        assertEquals(listOf(line), history())
        put(id, edit("Ana Souza", "active" to false, "revision" to 3)).body()
        assertEquals(true, put(id, edit("Ana Souza", "revision" to 4)).body()["active"].booleanValue())
        assertEquals(listOf(line), history())
    }

    /** O pedido repetido devolve o primeiro resultado sem gravar nem avisar de novo; com outros dados, é outro cadastro. */
    @Test fun aRepeatedRequestReturnsTheFirstResult(events: ApplicationEvents) {
        fun facts() = events.stream(PartiesChanged::class.java).toList()
        val request = party("Papelaria", "document" to CNPJ)
        val saved = post(request).body()
        assertEquals(saved, post(request).body())
        assertEquals(listOf(1, 1), listOf(count("party"), count("party_role")))
        assertEquals(listOf(PartiesChanged(CompanyId(company))), facts())
        post(request + ("name" to "Outra")).refuses(409, STALE)
        put(saved["id"].stringValue(), edit("Papelaria", "document" to CNPJ)).body()
        assertEquals(2, facts().size)
        post(request).refuses(409, STALE)
        assertEquals(1, count("party"))
    }

    /**
     * A resposta se perdeu e a tela reenvia a edição, a inativação ou a reativação: o parceiro volta como foi gravado, sem outra
     * linha no histórico nem outro fato. Se o gravado é outro, ou já teve outra edição, é conflito.
     */
    @Test fun aRepeatedEditReturnsTheSavedParty(events: ApplicationEvents) {
        fun facts() = events.stream(PartiesChanged::class.java).count()
        val id = register("Papelaria")
        val inactivation = edit("Papelaria Central", "document" to "11.222.333/0001-81", "active" to false)
        val saved = put(id, inactivation).body()
        assertEquals(listOf(false, 2), listOf(saved["active"].booleanValue(), saved["revision"].intValue()))
        assertEquals(saved, put(id, inactivation).body())
        assertEquals(listOf("parties.deactivate $company/$id allowed Revisão 2"), history())
        assertEquals(2, facts())
        for (change in listOf("name" to "Papelaria", "roles" to listOf("customer"), "document" to null, "phone" to "1", "active" to true)) {
            put(id, inactivation + change).refuses(409, STALE)
        }
        val reactivation = inactivation + mapOf("active" to true, "revision" to 2)
        val again = put(id, reactivation).body()
        assertEquals(again, put(id, reactivation).body())
        put(id, inactivation).refuses(409, STALE)
        assertEquals(listOf(again, 1, 3L), listOf(get("/$id").body(), history().size, facts()))
    }

    /** Um documento é de um parceiro só na empresa, mesmo inativo. Outra empresa tem o próprio cadastro. */
    @Test fun aDocumentBelongsToOnePartyOfTheCompany() {
        val first = register("Papelaria", "document" to CNPJ)
        post(party("Outra", "document" to "11.222.333/0001-81")).refuses(409, DUPLICATE)
        put(first, edit("Papelaria", "document" to CNPJ, "active" to false)).body()
        post(party("Outra", "document" to CNPJ)).refuses(409, DUPLICATE)
        val second = register("Outra")
        put(second, edit("Outra", "document" to CNPJ)).refuses(409, DUPLICATE)
        register("Papelaria", "document" to CNPJ, company = sibling)
        register("Sem documento")
        put(first, edit("Papelaria", "revision" to 2)).body()
        assertEquals(CNPJ, put(second, edit("Outra", "document" to CNPJ)).body()["document"].stringValue())
    }

    @Test fun theListFiltersAndFollowsTheAlphabet() {
        register("Zuleide Lima", "roles" to listOf("employee"), "document" to CPF)
        register("Ângela Souza", "roles" to listOf("customer", "employee"))
        val bakery = register("bar do João", "document" to "12.ABC.345/01DE-35")
        put(bakery, edit("bar do João", "document" to "12ABC34501DE35", "active" to false)).body()
        assertEquals(listOf("Ângela Souza", "bar do João", "Zuleide Lima"), names())
        val found = mapOf(
            "?search=angela" to listOf("Ângela Souza"),
            "?search=joao" to listOf("bar do João"),
            "?search=12.abc.345" to listOf("bar do João"),
            "?search=982.247-25" to listOf("Zuleide Lima"),
            "?search=%25" to emptyList(),
            "?role=employee" to listOf("Ângela Souza", "Zuleide Lima"),
            "?role=customer&search=souza" to listOf("Ângela Souza"),
            "?active=false" to listOf("bar do João"),
            "?active=true&role=employee" to listOf("Ângela Souza", "Zuleide Lima"),
            "?active=false&role=employee" to emptyList(),
        )
        for ((query, names) in found) assertEquals(names, names(query), query)
        get("?role=fornecedor").refuses(400, "Papel desconhecido.")
        get("?active=talvez").refuses(400, "Dados inválidos.")
        get("?after=x").refuses(400, "Página inválida.")
        get("?search=${"a".repeat(101)}").refuses(400, "Busque com até 100 caracteres.")
    }

    /** A página vira no meio de três nomes iguais, que têm o separador do cursor: o id desempata, e ninguém se repete nem se perde. */
    @Test fun thePagesCoverEveryPartyOnce() {
        val names = List(99) { "Cliente ${it / 2}" } + List(3) { "Zélia ~ Lima" }
        db.batchUpdate(
            "insert into party(company_id,id,name,active,revision,request_id) values(?,?,?,true,1,?)",
            names.map { arrayOf<Any>(company, UUID.randomUUID(), it, UUID.randomUUID()) },
        )
        db.update("insert into party_role(company_id,party_id,role) select company_id,id,'customer' from party where company_id=?", company)
        val first = get().body()
        val second = get("?after=${first["next"].stringValue()}").body()
        assertEquals(listOf(100, 2), listOf(first, second).map { it["items"].size() })
        assertEquals(true, second["next"].isNull)
        val shown = listOf(first, second).flatMap { page ->
            page["items"].values().map { it["id"].stringValue() to it["name"].stringValue() }
        }
        assertEquals(102, shown.toSet().size)
        assertEquals(names.sorted(), shown.map { it.second }.sorted())
        assertEquals(List(3) { "Zélia ~ Lima" }, shown.takeLast(3).map { it.second })
    }

    /** O mesmo grupo, a mesma pessoa, outra empresa: o parceiro de uma não existe na outra, nem pela chave do pedido. */
    @Test fun aPartyOfAnotherCompanyDoesNotExist() {
        val request = party("Papelaria", "document" to CNPJ)
        val id = post(request).body()["id"].stringValue()
        get("/$id", sibling).refuses(404, MISSING)
        put(id, edit("Invadida"), sibling).refuses(404, MISSING)
        assertEquals(emptyList<String>(), names(company = sibling))
        val other = post(request, sibling).body()["id"].stringValue()
        assertEquals(listOf("Papelaria"), names(company = sibling))
        put(other, edit("Papelaria da filial", "roles" to listOf("customer")), sibling).body()
        assertEquals(listOf("Papelaria"), names())
        assertEquals("supplier", get("/$id").body()["roles"].single().stringValue())
    }

    /** A chave é a empresa com o id: nem um id repetido em outra empresa mistura os dois cadastros. */
    @Test fun theSameIdInAnotherCompanyIsAnotherParty() {
        val id = register("Papelaria", "roles" to listOf("supplier"))
        db.update(
            "insert into party(company_id,id,name,active,revision,request_id) values(?,?,'Ana',true,1,?)",
            sibling,
            UUID.fromString(id),
            UUID.randomUUID(),
        )
        db.update("insert into party_role(company_id,party_id,role) values(?,?,'employee')", sibling, UUID.fromString(id))
        val ana = get("/$id", sibling).body()
        assertEquals(listOf("Ana", "employee"), listOf(ana["name"], ana["roles"].single()).map { it.stringValue() })
        put(id, edit("Papelaria Nova", "roles" to listOf("customer"))).body()
        assertEquals(ana, get("/$id", sibling).body())
        assertEquals(listOf("Papelaria Nova"), names("?role=customer"))
        assertEquals(emptyList<String>(), names("?role=employee"))
        assertEquals(emptyList<String>(), names("?role=customer", sibling))
    }

    @Test fun refusalsSayWhatToFix() {
        val refused = mapOf(
            party("") to "Informe um nome de até 160 caracteres.",
            party("a".repeat(161)) to "Informe um nome de até 160 caracteres.",
            party("Ana", "roles" to emptyList<String>()) to "Escolha ao menos um papel.",
            party("Ana", "document" to "529.982.247-26") to "CPF ou CNPJ inválido.",
            party("Ana", "email" to "ana") to "E-mail inválido.",
            party("Ana", "phone" to "1".repeat(41)) to "Informe um telefone de até 40 caracteres.",
            party("Ana", "address" to "a".repeat(256)) to "Informe um endereço de até 255 caracteres.",
            party("Ana", "roles" to listOf("chefe")) to "Dados inválidos.",
            party("Ana", "roles" to listOf("CUSTOMER")) to "Dados inválidos.",
            party("Ana", "roles" to listOf(null)) to "Dados inválidos.",
            party("Ana") - "roles" to "Dados inválidos.",
            party("Ana") - "name" to "Dados inválidos.",
            party("Ana") - "requestId" to "Dados inválidos.",
        )
        for ((body, message) in refused) post(body).refuses(400, message)
        assertEquals(0, count("party"))
        val id = register("Ana")
        put(id, edit("")).refuses(400, "Informe um nome de até 160 caracteres.")
        put(UUID.randomUUID().toString(), edit("Ana")).refuses(404, MISSING)
        get("/${UUID.randomUUID()}").refuses(404, MISSING)
        get("/x").refuses(400, "Dados inválidos.")
    }
}

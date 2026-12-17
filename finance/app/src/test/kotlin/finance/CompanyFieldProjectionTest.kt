package finance

import finance.access.api.Permission
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * O campo protegido do parceiro (documento, e-mail, telefone e endereço) só sai para quem tem a permissão dele, lida a cada
 * pedido. Quem não a tem lê o resto, não acha ninguém pelo documento e não grava: apagaria sem ver o que já está lá.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyFieldProjectionTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val company = "projecao-${UUID.randomUUID()}"
    private val party = UUID.randomUUID()
    private val fields = mapOf(
        "document" to "11222333000181",
        "email" to "contato@papelaria.example",
        "phone" to "(11) 5555-0100",
        "address" to "Rua das Flores, 10",
    )

    /** O que sai para quem só consulta. O campo novo do parceiro entra aqui, se for aberto, ou em [fields]. */
    private val open = setOf("id", "name", "roles", "active", "revision")

    @BeforeEach fun party() {
        db.createCompany(company)
        db.update(
            """insert into party(company_id,id,name,document,email,phone,address,active,revision,request_id)
                values(?,?,'Papelaria',?,?,?,?,true,1,?)""",
            company,
            party,
            *fields.values.toTypedArray(),
            UUID.randomUUID(),
        )
        db.update("insert into party_role(company_id,party_id,role) values(?,?,'supplier')", company, party)
    }

    private fun call(account: UUID, method: HttpMethod, route: String, status: Int, body: Any? = null): JsonNode {
        val answer = mvc.request(method, "/api/companies/$company/parties$route") {
            with(Demo.token(account))
            if (body != null) {
                contentType = APPLICATION_JSON
                content = json.writeValueAsString(body)
            }
        }.andReturn().response
        assertEquals(status, answer.status, "$method $route")
        return json.readTree(answer.getContentAsString(Charsets.UTF_8).ifEmpty { "null" })
    }

    private fun read(account: UUID, route: String = "", status: Int = 200) = call(account, HttpMethod.GET, route, status)

    private fun protectedFields(party: JsonNode): Map<String, String?> =
        fields.mapValues { (field, _) -> party[field].takeUnless { it.isNull }?.stringValue() }

    private fun filled(party: JsonNode) = party.properties().filterNot { it.value.isNull }.map { it.key }.toSet()

    @Test fun contactsLeaveOnlyForWhoMaySeeThem() {
        val account = db.createAccount()
        for (route in listOf("", "/$party")) read(account, route, 403)
        db.join(company, account)
        for (route in listOf("", "/$party")) read(account, route, 403)
        db.allow(company, account, Permission.PARTIES_OPEN)
        for (shown in listOf(read(account)["items"].single(), read(account, "/$party"))) {
            assertEquals("Papelaria", shown["name"].stringValue())
            assertEquals(open, filled(shown), "campo à mostra sem a permissão dos contatos: falta o `takeIf { seesContacts }`")
        }
        db.allow(company, account, Permission.PARTIES_CONTACTS)
        for (shown in listOf(read(account)["items"].single(), read(account, "/$party"))) {
            assertEquals(fields, protectedFields(shown))
            assertEquals(shown.propertyNames().toSet(), filled(shown), "preencha o campo novo no parceiro deste teste")
        }
        for (route in listOf("", "/$party")) read(Demo.administrator, route, 403)
    }

    /** A busca que acha pelo documento o revelaria, algarismo por algarismo. */
    @Test fun whoDoesNotSeeTheDocumentDoesNotFindAPartyByIt() {
        val account = db.createAccount().also { db.join(company, it, Permission.PARTIES_OPEN) }
        fun found(search: String) = read(account, "?search=$search")["items"].size()
        assertEquals(listOf(1, 0, 0), listOf("papel", "11222333", "11.222").map(::found))
        db.allow(company, account, Permission.PARTIES_CONTACTS)
        assertEquals(listOf(1, 1, 1), listOf("papel", "11222333", "11.222").map(::found))
    }

    /** A negativa vem antes da leitura do corpo, e só a permissão de cadastrar não basta. */
    @Test fun writingTakesTheWholeRecord() {
        val account = db.createAccount().also { db.join(company, it, Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS) }
        val edit = fields + mapOf("name" to "Papelaria", "roles" to listOf("supplier"), "active" to true, "revision" to 1)
        val another = edit - "document"
        fun write(status: Int, body: Any) {
            call(account, HttpMethod.PUT, "/$party", status, body)
            call(account, HttpMethod.POST, "", status, if (body == edit) another + ("requestId" to UUID.randomUUID()) else body)
        }
        for (body in listOf(edit, "corpo inválido")) write(403, body)
        db.allow(company, account, Permission.PARTIES_WRITE)
        write(200, edit)
        db.update(
            "delete from person_rule where company_id=? and account_id=? and permission_key=?",
            company,
            account,
            "parties.data.contacts",
        )
        write(403, edit)
    }
}

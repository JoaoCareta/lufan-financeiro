package finance

import finance.access.application.DirectoryIdentity
import finance.harness.RepoFiles
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInfo
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.convention.TestBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

private const val ADMINISTRATION = "/api/companies/{company}/administration"
private const val PARTIES = "/api/companies/{company}/parties"

/**
 * Cada resposta da API cabe no esquema que o `docs/openapi.json` declara para ela, sem campo a mais. Toda rota do contrato, que o
 * `ContractTest` iguala às da aplicação, tem aqui ao menos uma resposta de sucesso conferida.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResponseContractTest @Autowired constructor(private val mvc: MockMvc, private val db: JdbcTemplate, private val json: ObjectMapper) {
    @TestBean(methodName = FAKE_DIRECTORY)
    lateinit var identity: DirectoryIdentity

    private val contract = json.readTree(RepoFiles.doc("openapi.json"))

    /**
     * O esquema que o MariaDB valida, com as referências expandidas. O banco não tem `integer`: é o número múltiplo de 1. Um
     * objeto só aceita as propriedades que declara.
     */
    private fun validationSchema(node: JsonNode): Any {
        if (node.isArray) return node.values().map(::validationSchema)
        if (!node.isObject) return node
        node["\$ref"]?.let { return validationSchema(contract.at(it.stringValue().removePrefix("#"))) }
        val fields = node.properties().filterNot { it.key == "nullable" || it.key == "example" }
            .associateTo(mutableMapOf()) { (key, value) -> key to validationSchema(value) }
        if ("properties" in fields) fields.putIfAbsent("additionalProperties", false)
        if (node["type"]?.stringValue() == "integer") {
            fields["type"] = "number"
            fields.putIfAbsent("multipleOf", 1)
        }
        val nullable = node["nullable"]?.booleanValue() == true
        return if (nullable) mapOf("anyOf" to listOf(fields, mapOf("type" to "null"))) else fields
    }

    /** Chama a rota [template] como [by], confere o [status] e o corpo com o contrato, e devolve o corpo. */
    private fun call(
        method: HttpMethod,
        template: String,
        status: Int,
        by: UUID? = Demo.administrator,
        id: String = "",
        query: String = "",
        body: Map<String, Any?>? = null,
    ): JsonNode {
        val path = template.replace("{company}", Demo.COMPANY).replace("{id}", id) + query
        val actual = mvc.request(method, path) {
            by?.let { with(Demo.token(it)) }
            if (body != null) {
                contentType = MediaType.APPLICATION_JSON
                content = json.writeValueAsString(body)
            }
        }.andReturn().response
        val route = "$method $template ($status)"
        val text = actual.getContentAsString(Charsets.UTF_8)
        assertEquals(status, actual.status, "$route: $text")
        val definition = contract["paths"][template][method.name().lowercase()]["responses"].path(status.toString())
        assertTrue(definition.isObject, "Resposta fora do contrato: $route")
        if (status in 200..299) answered += "$method $template"
        if (!definition.has("content")) {
            assertEquals("", text, "$route: o contrato não declara corpo")
            return json.readTree("null")
        }
        val media = MediaType.parseMediaType(checkNotNull(actual.contentType))
        val schema = json.writeValueAsString(validationSchema(definition["content"]["${media.type}/${media.subtype}"]["schema"]))
        assertEquals(1, db.one("select json_schema_valid(?,?)", Int::class.java, schema, text), "$route: $text não cabe em $schema")
        return json.readTree(text)
    }

    @Test fun theOpenRoutesMatchTheirSchemas() {
        call(HttpMethod.GET, "/api/tenant", 200, by = null)
        call(HttpMethod.GET, "/api/ready", 200, by = null)
        call(HttpMethod.GET, "/api/ready/detail", 200)
        call(HttpMethod.GET, "/api/ready/detail", 401, by = null)
        call(HttpMethod.GET, "/api/me/context", 200)
        call(HttpMethod.GET, "/api/me/context", 401, by = null)
        call(HttpMethod.GET, "/api/me/context", 403, by = UUID.randomUUID())
    }

    @Test fun theAdministrationMatchesItsSchemas() {
        val profiles = "$ADMINISTRATION/profiles"
        val profile = mapOf("id" to UUID.randomUUID(), "name" to "Contrato", "rights" to listOf("parties.open"))
        val profileId = call(HttpMethod.POST, profiles, 200, body = profile)["id"].stringValue()
        call(HttpMethod.POST, profiles, 400, body = profile + mapOf("rights" to emptyList<String>()))
        call(HttpMethod.POST, profiles, 409, body = profile + mapOf("name" to "Outro"))

        val people = "$ADMINISTRATION/people"
        val rules = listOf(mapOf("key" to "parties.data.contacts", "decision" to "deny"))
        val person = mapOf("name" to "Maria", "profileId" to profileId, "rules" to rules, "email" to "maria@empresa.example")
        val credentials = mapOf("login" to "maria.contrato", "temporaryPassword" to "temporaria-local-1234")
        val id = call(HttpMethod.POST, people, 200, body = person + credentials)["id"].stringValue()
        call(HttpMethod.POST, people, 400, body = person)
        call(HttpMethod.GET, people, 200)
        call(HttpMethod.GET, people, 400, query = "?after=x")
        call(HttpMethod.GET, "$people/{id}", 200, id = id)
        call(HttpMethod.GET, "$people/{id}", 404, id = UUID.randomUUID().toString())
        call(HttpMethod.PUT, "$people/{id}", 200, id = id, body = person + mapOf("revision" to 1, "administrator" to true))
        call(HttpMethod.PUT, "$people/{id}", 409, id = id, body = person + mapOf("revision" to 1))
        call(HttpMethod.GET, ADMINISTRATION, 200)
        call(HttpMethod.GET, ADMINISTRATION, 401, by = null)
        call(HttpMethod.GET, ADMINISTRATION, 403, by = Demo.reader)

        call(HttpMethod.PUT, "$profiles/{id}", 200, id = profileId, body = profile + mapOf("revision" to 1))
        call(HttpMethod.DELETE, "$profiles/{id}", 400, id = profileId)
        call(HttpMethod.DELETE, "$profiles/{id}", 409, id = profileId, query = "?revision=1")
        call(HttpMethod.DELETE, "$profiles/{id}", 204, id = profileId, query = "?revision=2")
        call(HttpMethod.DELETE, "$profiles/{id}", 404, id = profileId, query = "?revision=2")
        val revision = call(HttpMethod.GET, "$people/{id}", 200, id = id)["revision"].intValue()
        call(HttpMethod.DELETE, "$people/{id}", 204, id = id, query = "?revision=$revision")
        val names = call(HttpMethod.GET, "$ADMINISTRATION/history", 200)["names"]
        assertEquals(listOf("Contrato", "Maria (Removido)"), listOf(profileId, id).map { names[it].stringValue() })
    }

    @Test fun thePartiesMatchTheirSchemas() {
        val party = mapOf("name" to "Papelaria", "roles" to listOf("supplier", "customer"), "document" to "529.982.247-25")
        val request =
            party + mapOf("requestId" to UUID.randomUUID(), "email" to "a@papelaria.example", "phone" to "1", "address" to "Rua 1")
        val id = call(HttpMethod.POST, PARTIES, 200, body = request)["id"].stringValue()
        call(HttpMethod.POST, PARTIES, 400, body = request + ("roles" to emptyList<String>()))
        call(HttpMethod.POST, PARTIES, 409, body = request + ("name" to "Outra"))
        call(HttpMethod.GET, PARTIES, 200)
        call(HttpMethod.GET, PARTIES, 200, by = Demo.restricted)
        call(HttpMethod.GET, PARTIES, 400, query = "?role=x")
        call(HttpMethod.GET, "$PARTIES/{id}", 200, id = id)
        call(HttpMethod.GET, "$PARTIES/{id}", 404, id = UUID.randomUUID().toString())
        val edit = party + mapOf("active" to false, "revision" to 1)
        call(HttpMethod.PUT, "$PARTIES/{id}", 200, id = id, body = edit)
        call(HttpMethod.PUT, "$PARTIES/{id}", 400, id = id, body = edit - "active")
        call(HttpMethod.PUT, "$PARTIES/{id}", 404, id = UUID.randomUUID().toString(), body = edit)
        call(HttpMethod.PUT, "$PARTIES/{id}", 409, id = id, body = edit)
        for ((method, route) in listOf(
            HttpMethod.GET to PARTIES,
            HttpMethod.POST to PARTIES,
            HttpMethod.GET to "$PARTIES/{id}",
            HttpMethod.PUT to "$PARTIES/{id}",
        )) {
            call(method, route, 401, by = null, id = id, body = request)
            call(method, route, 403, by = Demo.ungranted, id = id, body = request)
        }
    }

    /** Também depois do teste que falhou: só um teste que não foi pedido deixa a classe incompleta. */
    @AfterEach fun ran(test: TestInfo) {
        ran += test.testMethod.get().name
    }

    companion object {
        private val ran = mutableSetOf<String>()
        private val answered = mutableSetOf<String>()

        /** Vale quando a classe rodou inteira, como em todo estágio da verificação: um teste pedido sozinho não responde a todas. */
        @AfterAll
        @JvmStatic
        fun everyRouteOfTheContractWasAnswered() {
            val tests = ResponseContractTest::class.java.declaredMethods.filter { it.isAnnotationPresent(Test::class.java) }.map { it.name }
            if (!ran.containsAll(tests)) return
            val declared = ObjectMapper().readTree(RepoFiles.doc("openapi.json"))["paths"].properties().flatMap { (path, operations) ->
                operations.propertyNames().map { "${it.uppercase()} $path" }
            }
            assertEquals(emptyList<String>(), declared - answered, "rota do contrato sem resposta conferida")
        }
    }
}

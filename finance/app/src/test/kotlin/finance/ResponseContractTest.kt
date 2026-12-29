package finance

import finance.access.api.Permission
import finance.access.application.DirectoryIdentity
import finance.harness.RepoFiles
import finance.portrait.RouteSamples
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
import tools.jackson.module.kotlin.readValue
import java.util.UUID

private const val ADMINISTRATION = "/api/companies/{company}/administration"
private const val PARTIES = "/api/companies/{company}/parties"
private const val CHART = "/api/companies/{company}/chart"
private const val TREASURY = "/api/companies/{company}/treasury"
private const val PAYABLES = "/api/companies/{company}/payables"
private const val RECEIVABLES = "/api/companies/{company}/receivables"
private const val REPORTS = "/api/companies/{company}/reports"

/**
 * Cada resposta da API, e cada corpo que ela aceita, cabe no esquema que o `docs/openapi.json` declara, sem campo a mais. Toda rota do contrato, que o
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

    private fun assertFits(schema: JsonNode, text: String, where: String) {
        val expanded = json.writeValueAsString(validationSchema(schema))
        assertEquals(1, db.one("select json_schema_valid(?,?)", Int::class.java, expanded, text), "$where: $text não cabe em $expanded")
    }

    /**
     * Chama a rota [template] como [by], no registro [id] ou no de exemplo. Confere com o contrato o [status], a resposta, que devolve,
     * e o [body] que a rota aceitou: ele leva nulo no campo opcional, para o `nullable` do contrato ser conferido também.
     */
    private fun call(
        method: HttpMethod,
        template: String,
        status: Int,
        by: UUID? = Demo.administrator,
        id: String? = null,
        query: String = "",
        body: Map<String, Any?>? = null,
    ): JsonNode {
        val path = RouteSamples.fill(template, Demo.COMPANY, id) + query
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
        val operation = contract["paths"][template][method.name().lowercase()]
        val definition = operation["responses"].path(status.toString())
        assertTrue(definition.isObject, "Resposta fora do contrato: $route")
        if (status in 200..299) {
            answered += "$method $template"
            val form = operation.at("/requestBody/content/application~1json/schema")
            if (body != null) assertFits(form, json.writeValueAsString(body), "$route, corpo do pedido")
        }
        if (!definition.has("content")) {
            assertEquals("", text, "$route: o contrato não declara corpo")
            return json.readTree("null")
        }
        val media = MediaType.parseMediaType(checkNotNull(actual.contentType))
        assertFits(definition["content"]["${media.type}/${media.subtype}"]["schema"], text, route)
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
        val person = mapOf(
            "name" to "Maria",
            "login" to "maria.contrato",
            "temporaryPassword" to "temporaria-local-1234",
            "profileId" to profileId,
            "rules" to rules,
            "email" to "maria@empresa.example",
        )
        val id = call(HttpMethod.POST, people, 200, body = person)["id"].stringValue()
        call(HttpMethod.POST, people, 200, body = person + mapOf("login" to "jose.contrato", "email" to "", "profileId" to null))
        call(HttpMethod.POST, people, 400, body = person - "login")
        call(HttpMethod.GET, people, 200)
        call(HttpMethod.GET, people, 400, query = "?after=x")
        call(HttpMethod.GET, "$people/{id}", 200, id = id)
        call(HttpMethod.GET, "$people/{id}", 404, id = UUID.randomUUID().toString())
        val edit = person + mapOf("temporaryPassword" to null, "administrator" to true, "revision" to 1)
        call(HttpMethod.PUT, "$people/{id}", 200, id = id, body = edit)
        call(HttpMethod.PUT, "$people/{id}", 409, id = id, body = edit + ("name" to "Outra"))
        call(HttpMethod.GET, ADMINISTRATION, 200)
        call(HttpMethod.GET, ADMINISTRATION, 401, by = null)
        call(HttpMethod.GET, ADMINISTRATION, 403, by = Demo.reader)

        call(HttpMethod.PUT, "$profiles/{id}", 200, id = profileId, body = profile - "id" + mapOf("description" to "", "revision" to 1))
        call(HttpMethod.DELETE, "$profiles/{id}", 400, id = profileId)
        call(HttpMethod.DELETE, "$profiles/{id}", 409, id = profileId, query = "?revision=1")
        call(HttpMethod.DELETE, "$profiles/{id}", 204, id = profileId, query = "?revision=2")
        call(HttpMethod.DELETE, "$profiles/{id}", 404, id = UUID.randomUUID().toString(), query = "?revision=2")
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
        val unknown = listOf("document", "email", "phone", "address").associateWith { null }
        call(HttpMethod.POST, PARTIES, 200, body = request + unknown + ("requestId" to UUID.randomUUID()))
        call(HttpMethod.POST, PARTIES, 400, body = request + ("roles" to emptyList<String>()))
        call(HttpMethod.POST, PARTIES, 409, body = request + ("name" to "Outra"))
        call(HttpMethod.GET, PARTIES, 200)
        call(HttpMethod.GET, PARTIES, 200, by = Demo.restricted)
        call(HttpMethod.GET, PARTIES, 400, query = "?role=x")
        call(HttpMethod.GET, "$PARTIES/{id}", 200, id = id)
        call(HttpMethod.GET, "$PARTIES/{id}", 404, id = UUID.randomUUID().toString())
        val edit = request - "requestId" + mapOf("active" to false, "revision" to 1)
        call(HttpMethod.PUT, "$PARTIES/{id}", 200, id = id, body = edit)
        call(HttpMethod.PUT, "$PARTIES/{id}", 400, id = id, body = edit - "active")
        call(HttpMethod.PUT, "$PARTIES/{id}", 404, id = UUID.randomUUID().toString(), body = edit)
        call(HttpMethod.PUT, "$PARTIES/{id}", 409, id = id, body = edit + ("name" to "Outra"))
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

    @Test fun theChartMatchesItsSchemas() {
        val group = mapOf("requestId" to UUID.randomUUID(), "nature" to "expense", "name" to "Contrato")
        val groupId = call(HttpMethod.POST, "$CHART/groups", 200, body = group)["id"].stringValue()
        call(HttpMethod.POST, "$CHART/groups", 400, body = group + ("name" to ""))
        call(HttpMethod.POST, "$CHART/groups", 409, body = group + ("name" to "Outro"))
        val account = mapOf("requestId" to UUID.randomUUID(), "groupId" to groupId, "code" to "con-1", "name" to "Contrato")
        val accountId = call(HttpMethod.POST, "$CHART/accounts", 200, body = account)["id"].stringValue()
        call(
            HttpMethod.POST,
            "$CHART/accounts",
            200,
            body =
            account + mapOf("requestId" to UUID.randomUUID(), "code" to null, "name" to "Sem"),
        )
        call(HttpMethod.POST, "$CHART/accounts", 400, body = account + ("code" to "a_b"))
        call(HttpMethod.POST, "$CHART/accounts", 409, body = account + ("name" to "Outra"))
        call(HttpMethod.GET, CHART, 200)
        val groupEdit = mapOf("name" to "Contratos", "active" to true, "revision" to 1)
        val accountEdit = account - "requestId" + mapOf("active" to false, "revision" to 1)
        for ((route, id, edit) in listOf(
            Triple("$CHART/groups/{id}", groupId, groupEdit),
            Triple("$CHART/accounts/{id}", accountId, accountEdit),
        )) {
            call(HttpMethod.PUT, route, 200, id = id, body = edit)
            call(HttpMethod.PUT, route, 400, id = id, body = edit - "active")
            call(HttpMethod.PUT, route, 404, id = UUID.randomUUID().toString(), body = edit)
            call(HttpMethod.PUT, route, 409, id = id, body = edit + ("name" to "Outra"))
        }
        for ((method, route) in listOf(
            HttpMethod.GET to CHART,
            HttpMethod.POST to "$CHART/groups",
            HttpMethod.PUT to "$CHART/groups/{id}",
            HttpMethod.POST to "$CHART/accounts",
            HttpMethod.PUT to "$CHART/accounts/{id}",
        )) {
            call(method, route, 401, by = null, id = groupId, body = groupEdit)
            call(method, route, 403, by = Demo.ungranted, id = groupId, body = groupEdit)
        }
    }

    @Test fun theTreasuryMatchesItsSchemas() {
        val account = checkNotNull(RouteSamples.body("POST", "$TREASURY/accounts")).let { json.readValue<Map<String, Any?>>(it) }
        val accountId = call(HttpMethod.POST, "$TREASURY/accounts", 200, body = account)["id"].stringValue()
        call(HttpMethod.POST, "$TREASURY/accounts", 400, body = account + ("opening" to "-1"))
        call(HttpMethod.POST, "$TREASURY/accounts", 409, body = account + ("name" to "Outra"))
        for (person in listOf(Demo.reader, Demo.restricted)) call(HttpMethod.GET, "$TREASURY/accounts", 200, by = person)
        val edit = account - "requestId" + mapOf("active" to true, "revision" to 1)
        call(HttpMethod.PUT, "$TREASURY/accounts/{id}", 200, id = accountId, body = edit + ("overdrawn" to true))
        call(HttpMethod.PUT, "$TREASURY/accounts/{id}", 400, id = accountId, body = edit - "active")
        call(HttpMethod.PUT, "$TREASURY/accounts/{id}", 404, id = UUID.randomUUID().toString(), body = edit)
        call(HttpMethod.PUT, "$TREASURY/accounts/{id}", 409, id = accountId, body = edit)
        val transfer = checkNotNull(RouteSamples.body("POST", "$TREASURY/transfers")).let { json.readValue<Map<String, Any?>>(it) }
        val reversal = mapOf("requestId" to UUID.randomUUID(), "date" to "2026-11-28")
        val transferId = call(HttpMethod.POST, "$TREASURY/transfers", 200, body = transfer)["id"].stringValue()
        call(HttpMethod.POST, "$TREASURY/transfers", 400, body = transfer + ("amount" to "0"))
        call(HttpMethod.POST, "$TREASURY/transfers", 409, body = transfer + ("amount" to "11.00"))
        val undo = "$TREASURY/transfers/{id}/reversal"
        call(HttpMethod.POST, undo, 400, id = transferId, body = reversal + ("date" to "2026-11-27"))
        call(HttpMethod.POST, undo, 200, id = transferId, body = reversal)
        call(HttpMethod.POST, undo, 404, id = UUID.randomUUID().toString(), body = reversal)
        call(HttpMethod.POST, undo, 409, id = transferId, body = reversal + ("requestId" to UUID.randomUUID()))
        val statement = "$TREASURY/accounts/{id}/statement"
        call(HttpMethod.GET, statement, 200, id = Demo.financialAccount.toString(), query = "?from=2026-11-01&until=2026-11-30")
        call(HttpMethod.GET, statement, 400, query = "?after=x")
        call(HttpMethod.GET, statement, 404, id = UUID.randomUUID().toString())
        for ((method, route) in listOf(
            HttpMethod.GET to "$TREASURY/accounts",
            HttpMethod.POST to "$TREASURY/accounts",
            HttpMethod.PUT to "$TREASURY/accounts/{id}",
            HttpMethod.GET to statement,
            HttpMethod.POST to "$TREASURY/transfers",
            HttpMethod.POST to undo,
        )) {
            call(method, route, 401, by = null, id = accountId, body = edit)
            call(method, route, 403, by = Demo.ungranted, id = accountId, body = edit)
        }
    }

    /** Liquida e estorna nas duas naturezas: a ficha leva a liquidação de pé, com o estorno nulo, e a estornada. */
    @Test fun theSettlementsMatchTheirSchemas() {
        for (titles in listOf(PAYABLES, RECEIVABLES)) {
            val settle = "$titles/{id}/settlements"
            val reverse = "$settle/{settlement}/reversal"
            fun sample(route: String) = checkNotNull(RouteSamples.body("POST", route)).let { json.readValue<Map<String, Any?>>(it) } +
                ("requestId" to UUID.randomUUID())
            val (paid, undone) = sample(settle) to sample(reverse)
            call(HttpMethod.POST, settle, 400, body = paid + ("principal" to "0"))
            call(HttpMethod.POST, settle, 200, body = paid)
            call(HttpMethod.GET, "$titles/{id}", 200)
            call(HttpMethod.POST, settle, 409, body = paid + ("principal" to "11.00"))
            call(HttpMethod.POST, reverse, 400, body = undone + ("reason" to " "))
            call(HttpMethod.POST, reverse, 200, body = undone)
            call(HttpMethod.POST, reverse, 409, body = undone + ("requestId" to UUID.randomUUID()))
            for ((route, body) in listOf(settle to paid, reverse to undone)) {
                call(HttpMethod.POST, route, 404, id = UUID.randomUUID().toString(), body = body)
                call(HttpMethod.POST, route, 401, by = null, body = body)
                call(HttpMethod.POST, route, 403, by = Demo.ungranted, body = body)
            }
        }
    }

    /** As duas naturezas têm as mesmas rotas, com os mesmos esquemas. */
    @Test fun theTitlesMatchTheirSchemas() {
        for (titles in listOf(PAYABLES, RECEIVABLES)) {
            val request = checkNotNull(RouteSamples.body("POST", titles)).let { json.readValue<Map<String, Any?>>(it) }
            val whole = request + mapOf("requestId" to UUID.randomUUID(), "document" to "NF 1", "note" to "Sala 2", "installments" to 2)
            val issued = call(HttpMethod.POST, titles, 200, body = whole)["title"]["id"].stringValue()
            call(HttpMethod.POST, titles, 200, body = request + ("requestId" to UUID.randomUUID()))
            call(HttpMethod.POST, titles, 400, body = request + mapOf("requestId" to UUID.randomUUID(), "installments" to 0))
            call(HttpMethod.POST, titles, 409, body = whole + ("amount" to "11.00"))
            call(HttpMethod.GET, titles, 200, by = Demo.reader)
            call(HttpMethod.GET, titles, 400, query = "?status=x")
            val (title, cancellation) = "$titles/{id}" to "$titles/{id}/cancellation"
            call(HttpMethod.GET, title, 200, id = issued)
            val edit = whole - "requestId" - "installments" + ("revision" to 1)
            call(HttpMethod.PUT, title, 200, id = issued, body = edit + ("amount" to "12.00"))
            call(HttpMethod.PUT, title, 400, id = issued, body = edit - "revision")
            call(HttpMethod.PUT, title, 409, id = issued, body = edit)
            val reason = mapOf("reason" to "Lançado em dobro", "revision" to 2)
            call(HttpMethod.POST, cancellation, 400, id = issued, body = reason + ("reason" to " "))
            call(HttpMethod.POST, cancellation, 200, id = issued, body = reason)
            call(HttpMethod.POST, cancellation, 409, id = issued, body = reason + ("reason" to "Outro"))
            for ((method, route) in listOf(HttpMethod.GET to title, HttpMethod.PUT to title, HttpMethod.POST to cancellation)) {
                call(method, route, 404, id = UUID.randomUUID().toString(), body = edit + reason)
            }
            for ((method, route) in listOf(
                HttpMethod.GET to titles,
                HttpMethod.POST to titles,
                HttpMethod.GET to title,
                HttpMethod.PUT to title,
                HttpMethod.POST to cancellation,
            )) {
                call(method, route, 401, by = null, id = issued, body = edit)
                call(method, route, 403, by = Demo.ungranted, id = issued, body = edit)
            }
        }
    }

    /** O trimestre em que a demonstração tem títulos e liquidações: as listas não vêm vazias. */
    @Test fun theReportsMatchTheirSchemas() {
        val statement = "$REPORTS/income-statement"
        for (regime in listOf("accrual", "cash")) {
            val read = call(HttpMethod.GET, statement, 200, by = Demo.reader, query = "?regime=$regime&from=2026-10&until=2026-12")
            for (section in listOf("revenues", "expenses")) assertFalse(read[section]["groups"].isEmpty, "$regime, $section")
        }
        call(HttpMethod.GET, statement, 400, query = "?regime=x")
        call(HttpMethod.GET, statement, 401, by = null)
        call(HttpMethod.GET, statement, 403, by = Demo.ungranted)
        val flow = "$REPORTS/cash-flow"
        val read = call(HttpMethod.GET, flow, 200, by = Demo.reader, query = "?from=2026-10-01&until=2026-12-31")
        assertFalse(read["days"].isEmpty)
        call(HttpMethod.GET, flow, 400, query = "?from=2026-12-02&until=2026-12-01")
        call(HttpMethod.GET, flow, 401, by = null)
        call(HttpMethod.GET, flow, 403, by = Demo.restricted)
        val dashboard = "$REPORTS/dashboard"
        val whole = call(HttpMethod.GET, dashboard, 200, by = Demo.reader, query = "?month=2026-11")
        for (list in listOf("revenueByGroup", "expenseByGroup", "customers")) assertFalse(whole[list].isEmpty, list)
        assertFalse(whole["balances"]["items"].isEmpty)
        val onlyReports = db.createAccount().also { db.join(Demo.COMPANY, it, Permission.REPORTS_OPEN) }
        val partial = call(HttpMethod.GET, dashboard, 200, by = onlyReports)
        for (block in listOf("balances", "customers")) assertTrue(partial[block].isNull, block)
        call(HttpMethod.GET, dashboard, 400, query = "?month=1999-12")
        call(HttpMethod.GET, dashboard, 401, by = null)
        call(HttpMethod.GET, dashboard, 403, by = Demo.ungranted)
    }

    /**
     * Uma edição grava o cadastro inteiro por cima: o corpo sem um dos campos do contrato é recusado, porque supor o que falta
     * apagaria o que estava gravado, e num acesso as permissões.
     */
    @Test fun anEditNamesEveryField() {
        val edits = contract["paths"].properties().filter { (path, methods) -> methods.has("put") }
        assertTrue(edits.isNotEmpty())
        for ((path, methods) in edits) {
            val form = contract.at(methods.at("/put/requestBody/content/application~1json/schema/\$ref").stringValue().removePrefix("#"))
            val fields = form["properties"].propertyNames().toSet()
            val required = form["required"].values().map { it.stringValue() }.toSet()
            assertEquals(fields, required, "PUT $path: o campo opcional também é obrigatório, e `nullable`")
            val whole = json.readValue<Map<String, Any?>>(checkNotNull(RouteSamples.body("PUT", path)))
            call(HttpMethod.PUT, path, 200, body = whole)
            for (field in fields) {
                val refusal = call(HttpMethod.PUT, path, 400, body = whole - field)["error"].stringValue()
                assertEquals("Dados inválidos.", refusal, "PUT $path sem $field")
            }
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

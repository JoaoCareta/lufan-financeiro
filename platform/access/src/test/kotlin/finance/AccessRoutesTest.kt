package finance

import finance.access.adapters.web.AccessWeb
import finance.access.adapters.web.AdministrationController
import finance.access.adapters.web.TenantController
import finance.access.adapters.web.WorkContextController
import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.access.application.TenantLoginQuery
import finance.access.application.TenantRepository
import finance.access.domain.Decision
import finance.access.domain.PersonRule
import finance.access.domain.TenantAddress
import finance.shared.kernel.Actor
import finance.shared.web.ErrorHandler
import finance.shared.web.ValueJson
import finance.shared.web.keyedEnums
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader
import org.springframework.http.HttpMethod
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.mock.web.MockServletContext
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.context.support.GenericWebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import java.util.UUID

/** As rotas do Acesso, do pedido HTTP ao JSON, com os serviços de verdade sobre repositórios em memória. */
@Tag("unit")
class AccessRoutesTest {
    private val access = AccessFixture()
    private val json = JsonMapper.builder().addModule(KotlinModule.Builder().build()).addModule(ValueJson().kernelValues())
        .keyedEnums().build()
    private val boss = access.person(UUID(0, 1), "chefe", listOf(access.matriz, access.filial), administrator = true)
    private val readerId = UUID(0, 2)
    private val reader = access.person(readerId, "leitor", listOf(access.matriz)).also {
        access.held[access.matriz to readerId] = AccessFixture.Policy(false, null, listOf(PersonRule("parties.open", Decision.ALLOW)))
    }
    private val administration = "/api/companies/matriz/administration"

    private val tenants = object : TenantRepository {
        override fun realm(issuer: String) = null

        override fun addresses() = listOf(TenantAddress("acme.example", "Acme", "acme", "https://login.example/realms/acme"))

        override fun count() = 2
    }

    @EnableWebMvc
    class Web

    /** Uma rota de outro contexto, como as que vão usar a concessão. */
    @RestController
    @CompanyRoutes(CompanyModule.PARTIES)
    class Parties {
        @ScopedProjection
        @RequiresAction(Permission.PARTIES_OPEN)
        @GetMapping("/api/companies/{company}/parties")
        fun names(access: CompanyAccess) = listOf(access.actorName, access.company.value)

        @ScopedProjection
        @GetMapping("/api/companies/{company}/unguarded")
        fun unguarded(access: CompanyAccess) = access.actorName
    }

    private val mvc = GenericWebApplicationContext(MockServletContext()).apply {
        AnnotatedBeanDefinitionReader(this).register(Web::class.java, Parties::class.java, ErrorHandler::class.java)
        listOf(
            Json(json),
            AccessWeb(access.authorization),
            WorkContextController(access.contexts),
            TenantController(TenantLoginQuery(tenants)),
            AdministrationController(access.query, access.people, access.profileService),
        ).forEach { beanFactory.registerSingleton(it.javaClass.name, it) }
        refresh()
    }.let { MockMvcBuilders.webAppContextSetup(it).build() }

    class Json(private val mapper: JsonMapper) : WebMvcConfigurer {
        override fun configureMessageConverters(builder: HttpMessageConverters.ServerBuilder) {
            builder.withJsonConverter(JacksonJsonHttpMessageConverter(mapper))
        }
    }

    @AfterEach fun signOut() = SecurityContextHolder.clearContext()

    private fun signIn(actor: Actor) {
        val jwt = Jwt.withTokenValue("t").header("alg", "none").issuer(actor.issuer).subject(actor.subject).build()
        SecurityContextHolder.getContext().authentication = JwtAuthenticationToken(jwt)
    }

    private fun call(method: String, path: String, body: String? = null, host: String? = null): Pair<Int, String> {
        val request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path)
        body?.let { request.contentType("application/json").content(it) }
        host?.let { request.header("X-Forwarded-Host", it) }
        val response = mvc.perform(request).andReturn().response
        return response.status to response.getContentAsString(Charsets.UTF_8)
    }

    private fun ok(method: String, path: String, body: String? = null): JsonNode {
        val (status, reply) = call(method, path, body)
        assertEquals(200, status, reply)
        return json.readTree(reply)
    }

    private fun JsonNode.fields() = propertyNames().toSet()

    @Test fun thePeopleRoutesCreateReadEditAndRemove() {
        signIn(boss)
        val body = """{"id":"${UUID(0, 9)}","name":"Ana","login":"ana","temporaryPassword":"senha-de-entrada",""" +
            """"rules":[{"key":"parties.open","decision":"allow"}]}"""
        val person = ok("POST", "$administration/people", body)
        val fields = setOf("id", "name", "login", "email", "administrator", "profileId", "rules", "effective", "revision")
        assertEquals(fields, person.fields())
        assertEquals(setOf("moduleId", "access", "granted"), person["effective"][0].fields())
        assertEquals("Consultar", person["effective"][0]["access"].asString())
        val path = "$administration/people/${person["id"].asString()}"
        assertEquals(person, ok("GET", path))
        val edited = ok("PUT", path, """{"name":"Ana Maria","revision":1}""")
        assertEquals("Ana Maria" to 2, edited["name"].asString() to edited["revision"].asInt())
        val page = ok("GET", "$administration/people?q=Ana")
        assertEquals(setOf("items", "next"), page.fields())
        assertEquals(setOf("id", "name", "login", "administrator", "profileId"), page["items"][0].fields())
        assertEquals(409 to """{"error":"O cadastro foi alterado. Atualize a página."}""", call("DELETE", "$path?revision=1"))
        assertEquals(204 to "", call("DELETE", "$path?revision=2"))
        assertEquals(404 to """{"error":"Pessoa não encontrada."}""", call("GET", path))
    }

    @Test fun theProfileRoutesWriteAndTheDirectoryListsThem() {
        signIn(boss)
        val profile = ok("POST", "$administration/profiles", """{"name":"Consulta","rights":["parties.open"]}""")
        assertEquals(setOf("id", "name", "description", "rights", "revision", "members"), profile.fields())
        val view = ok("GET", administration)
        assertEquals(setOf("modules", "profiles"), view.fields())
        assertEquals(setOf("id", "name", "actions", "fields"), view["modules"][0].fields())
        assertEquals(setOf("key", "label", "requires"), view["modules"][0]["actions"][0].fields())
        assertEquals(profile, view["profiles"][0])
        val path = "$administration/profiles/${profile["id"].asString()}"
        assertEquals(2, ok("PUT", path, """{"name":"Leitura","rights":["parties.open"],"revision":1}""")["revision"].asInt())
        assertEquals(204 to "", call("DELETE", "$path?revision=2"))
        val history = ok("GET", "$administration/history?before=4")
        assertEquals(setOf("entries", "next", "names"), history.fields())
        val entry = setOf("id", "at", "actorName", "action", "target", "result", "reason", "ip", "occurrences", "lastAt")
        assertEquals(entry, history["entries"][0].fields())
        assertEquals(listOf(3L, 2L, 1L), history["entries"].toList().map { it["id"].asLong() })
    }

    /** A negativa não tem corpo e vem antes da leitura do pedido; a entrada malformada é 400. */
    @Test fun whoIsNotAnAdministratorIsRefusedBeforeTheBodyIsRead() {
        signIn(reader)
        for (path in listOf(administration, "$administration/history", "$administration/people", "$administration/people/$readerId")) {
            assertEquals(403 to "", call("GET", path), path)
        }
        assertEquals(403 to "", call("POST", "$administration/people", "{"))
        assertEquals(403 to "", call("GET", "/api/companies/inexistente/administration"))
        signIn(boss)
        val malformed = 400 to """{"error":"Dados inválidos."}"""
        assertEquals(malformed, call("POST", "$administration/people", "{"))
        assertEquals(malformed, call("GET", "$administration/people/abc"))
    }

    @Test fun theContextBelongsToWhoSignsTheToken() {
        signIn(reader)
        val context = ok("GET", "/api/me/context")
        assertEquals(setOf("accountId", "companies"), context.fields())
        assertEquals(readerId.toString(), context["accountId"].asString())
        assertEquals(setOf("id", "name", "groupName", "timeZone", "actions"), context["companies"][0].fields())
        assertEquals("""["parties.open"]""", context["companies"][0]["actions"].toString())
    }

    @Test fun theGrantReachesTheHandlerThatAsksForIt() {
        signIn(reader)
        assertEquals(200 to """["Leitor","matriz"]""", call("GET", "/api/companies/matriz/parties"))
        assertEquals(403 to "", call("GET", "/api/companies/filial/parties"))
        val failure = runCatching { call("GET", "/api/companies/matriz/unguarded") }.exceptionOrNull()
        assertTrue("Handler sem @RequiresAction" in generateSequence(failure) { it.cause }.last().message.orEmpty())
    }

    /** O endereço é o que o navegador abriu: o proxy repassa o original, que pode trazer a porta e os proxies do caminho. */
    @Test fun theLoginIsOfTheAddressTheBrowserOpened() {
        val login = """{"name":"Acme","realm":"acme","authUrl":"https://login.example","clientId":"financeiro-web"}"""
        for (host in listOf("acme.example", "ACME.example:8443", " acme.example , proxy.local")) {
            assertEquals(200 to login, call("GET", "/api/tenant", host = host), host)
        }
        val unknown = 404 to """{"error":"Empresa não encontrada."}"""
        for (host in listOf("outro.example", "", null)) assertEquals(unknown, call("GET", "/api/tenant", host = host), host)
    }
}

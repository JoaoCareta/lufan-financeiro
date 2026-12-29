package finance

import finance.access.api.CompanyDirectory
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.application.AuditLog
import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AuditAction
import finance.portrait.Route
import finance.portrait.RouteSamples
import finance.portrait.routes
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import java.util.Base64
import java.util.UUID

/** Dois clientes no mesmo banco: os dois grupos da demonstração, cada um com o próprio administrador. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantIsolationTest @Autowired constructor(
    private val mvc: MockMvc,
    private val db: JdbcTemplate,
    private val audit: AuditLog,
    private val calendar: CompanyDirectory,
    @param:Qualifier("requestMappingHandlerMapping") private val mapping: RequestMappingHandlerMapping,
) {
    private fun answer(method: HttpMethod, path: String, by: UUID, body: String? = null) = mvc.request(method, path) {
        with(Demo.token(by))
        contentType = APPLICATION_JSON
        content = body
    }.andReturn().response

    private fun status(method: HttpMethod, path: String, by: UUID, body: String? = null) = answer(method, path, by, body).status

    /** Todas as rotas de empresa da aplicação, para a rota nova entrar sozinha na conferência. */
    private fun companyRoutes() = mapping.routes().filter { "{company}" in it.path }.also { assertTrue(it.isNotEmpty()) }

    private fun status(route: Route, company: String, by: UUID, body: String? = null) =
        status(HttpMethod.valueOf(route.method), RouteSamples.fill(route.path, company) + "?revision=1", by, body)

    /** A negativa vem antes da leitura do corpo: nenhuma rota precisa de um para recusar. */
    @Test fun anAdministratorOfOneClientReachesNothingOfTheOther() {
        for ((company, stranger) in mapOf(
            Demo.OTHER_COMPANY to Demo.administrator,
            Demo.COMPANY to Demo.otherAdministrator,
        )) {
            for (route in companyRoutes()) assertEquals(403, status(route, company, stranger), "${route.key} em $company")
        }
    }

    /** As amostras são registros do primeiro grupo: pela empresa do outro, nem a administradora dela os acha. */
    @Test fun idsOfTheOtherClientAreNotFoundThroughTheOwnCompany() {
        for (route in companyRoutes().filter { RouteSamples.pointsToARecord(it.path) }) {
            val answer = status(route, Demo.OTHER_COMPANY, Demo.otherAdministrator, RouteSamples.body(route.method, route.path))
            assertEquals(404, answer, "${route.key}; o 400 é da validação: o corpo de exemplo em RouteSamples não serve mais")
        }
    }

    /** A lista não leva id no caminho: sem a empresa no `where`, ela responde 200 com os registros de todos os clientes. */
    @Test fun noListShowsARecordOfTheOtherClient() {
        audit.record(Demo.actor(Demo.administrator), AuditAction.ACCOUNT_UPDATE, "${Demo.COMPANY}/${Demo.reader}", AUDIT_ALLOWED, "Ensaio")
        val id = Regex("""[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""")
        fun ids(route: Route, company: String, by: UUID): Set<String> {
            val page = answer(HttpMethod.GET, RouteSamples.fill(route.path, company), by)
            assertEquals(200, page.status, "${route.key} em $company")
            return id.findAll(page.contentAsString).map { it.value }.toSet()
        }
        for (route in companyRoutes().filter { it.method == "GET" && !RouteSamples.pointsToARecord(it.path) && !isReport(it) }) {
            val own = ids(route, Demo.COMPANY, Demo.administrator)
            assertTrue(own.isNotEmpty(), "${route.key}: ponha em seed/demo um registro de ${Demo.COMPANY} que a lista mostre")
            val leaked = own intersect ids(route, Demo.OTHER_COMPANY, Demo.otherAdministrator)
            assertEquals(emptySet<String>(), leaked, "${route.key} mostra registro de outro cliente: falta a empresa no `where`")
        }
    }

    private fun isReport(route: Route) = route.handler.beanType.getAnnotation(CompanyRoutes::class.java)?.module == CompanyModule.REPORTS

    /** O relatório soma, e não traz id que denuncie o vazamento: o título novo de um cliente muda o dele, e não o do outro. */
    @Test fun noReportCountsAFactOfTheOtherClient() {
        val reports = companyRoutes().filter(::isReport)
        assertTrue(reports.isNotEmpty())
        val clients = listOf(Demo.COMPANY to Demo.administrator, Demo.OTHER_COMPANY to Demo.otherAdministrator)
        fun read() = clients.map { (company, by) ->
            reports.map { route ->
                val page = answer(HttpMethod.valueOf(route.method), RouteSamples.fill(route.path, company), by)
                assertEquals(200, page.status, "${route.key} em $company")
                "${route.key} ${page.contentAsString}"
            }
        }
        val (own, other) = read()
        val today = calendar.today(CompanyId(Demo.COMPANY))
        val title = UUID.randomUUID()
        db.update(
            """insert into title(company_id,id,plan_id,installment,installments,kind,party_id,account_id,description,competence,due_date,
                amount,balance,revision) values(?,?,?,1,1,'receivable',?,?,'Ensaio',?,?,7.77,7.77,1)""",
            Demo.COMPANY,
            title,
            title,
            Demo.customer,
            Demo.chartAccount,
            today.withDayOfMonth(1),
            today,
        )
        val (ownAfter, otherAfter) = read()
        assertEquals(emptySet<String>(), own.toSet() intersect ownAfter.toSet(), "o título novo não mudou o relatório de quem o lançou")
        assertEquals(other, otherAfter, "o relatório conta o título de outro cliente: falta a empresa no `where`")
    }

    /** Suspender o cliente fecha o acesso de todas as contas do grupo na hora, sem esperar o token vencer. */
    @Test fun aSuspendedClientLosesAccessAtOnceAndComesBackWhenReactivated() {
        fun context(account: UUID) = status(HttpMethod.GET, "/api/me/context", account)
        assertEquals(200, context(Demo.otherAdministrator))
        db.update("update tenant set suspended_at=utc_timestamp(6) where group_id=?", Demo.OTHER_GROUP)
        assertEquals(403, context(Demo.otherAdministrator))
        assertEquals(200, context(Demo.administrator))
        db.update("update tenant set suspended_at=null where group_id=?", Demo.OTHER_GROUP)
        assertEquals(200, context(Demo.otherAdministrator))
    }

    @Test fun anAccountOnlyCountsWithTheIssuerOfItsOwnGroup() {
        val foreign = "https://outro-cliente.example/realms/outro"
        val account = db.createAccount()
        assertEquals(200, status(HttpMethod.GET, "/api/me/context", account))
        db.update("update account set issuer=? where id=?", foreign, account)
        mvc.get("/api/me/context") { with(jwt().jwt { it.subject(account.toString()).issuer(foreign) }) }
            .andExpect { status { isForbidden() } }
    }

    /** O emissor decide antes da assinatura: o de ninguém é recusado sem procurar chave nenhuma. */
    @Test fun aTokenOfAnUnknownIssuerIsRefused() {
        fun part(json: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
        val token = listOf("""{"alg":"RS256"}""", """{"iss":"https://desconhecido.example/realms/x","sub":"x"}""", "assinatura")
        mvc.get("/api/me/context") { header("Authorization", "Bearer " + token.joinToString(".", transform = ::part)) }
            .andExpect { status { isUnauthorized() } }
    }

    @Test fun theLoginPageFindsTheClientByItsAddressAndRevealsNoOther() {
        val name = db.one("select name from business_group where id=?", String::class.java, Demo.GROUP)
        for ((header, address) in listOf("Host" to "localhost", "X-Forwarded-Host" to "LOCALHOST:18080, proxy.interno")) {
            mvc.get("/api/tenant") { header(header, address) }.andExpect {
                status { isOk() }
                jsonPath("$.name") { value(name) }
                jsonPath("$.realm") { value(Demo.REALM) }
                jsonPath("$.authUrl") { value(Demo.issuer.substringBefore("/realms/")) }
                jsonPath("$.clientId") { value("financeiro-web") }
            }
        }
        fun another() = mvc.get("/api/tenant") { header("Host", "outra-empresa.example") }
        another().andExpect {
            status { isNotFound() }
            jsonPath("$.error") { value("Empresa não encontrada.") }
        }
        // Com um cliente só, qualquer endereço leva a ele: não há outro a revelar. Suspenso, nem o próprio endereço.
        db.update("delete from tenant where group_id<>?", Demo.GROUP)
        another().andExpect { status { isOk() } }
        db.update("update tenant set suspended_at=utc_timestamp(6) where group_id=?", Demo.GROUP)
        mvc.get("/api/tenant") { header("Host", "localhost") }.andExpect { status { isNotFound() } }
    }
}

package finance

import finance.access.api.CompanyDirectory
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.application.AuditLog
import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AuditAction
import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.portrait.Route
import finance.portrait.RouteSamples
import finance.portrait.routes
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.titles.api.TitleKind.RECEIVABLE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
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
import java.time.YearMonth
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

    private fun ids(text: String): Set<String> =
        Regex("""[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}""").findAll(text).map { it.value }.toSet()

    /** A lista não leva id no caminho: sem a empresa no `where`, ela responde 200 com os registros de todos os clientes. */
    @Test fun noListShowsARecordOfTheOtherClient() {
        audit.record(Demo.actor(Demo.administrator), AuditAction.ACCOUNT_UPDATE, "${Demo.COMPANY}/${Demo.reader}", AUDIT_ALLOWED, "Ensaio")
        fun ids(route: Route, company: String, by: UUID): Set<String> {
            val page = answer(HttpMethod.GET, RouteSamples.fill(route.path, company), by)
            assertEquals(200, page.status, "${route.key} em $company")
            return ids(page.contentAsString)
        }
        for (route in companyRoutes().filter { it.method == "GET" && !RouteSamples.pointsToARecord(it.path) && !isReport(it) }) {
            val own = ids(route, Demo.COMPANY, Demo.administrator)
            assertTrue(own.isNotEmpty(), "${route.key}: ponha em seed/demo um registro de ${Demo.COMPANY} que a lista mostre")
            val leaked = own intersect ids(route, Demo.OTHER_COMPANY, Demo.otherAdministrator)
            assertEquals(emptySet<String>(), leaked, "${route.key} mostra registro de outro cliente: falta a empresa no `where`")
        }
    }

    private fun isReport(route: Route) = route.handler.beanType.getAnnotation(CompanyRoutes::class.java)?.module == CompanyModule.REPORTS

    /**
     * O relatório soma, e pode não trazer id nenhum que denuncie o vazamento. Um fato novo de cada tipo muda os de um cliente, e não os do
     * outro: um título vencendo hoje, a liquidação de parte dele com juros, multa e desconto, uma conta aberta hoje e uma de antes do mês.
     */
    @Test fun noReportCountsAFactOfTheOtherClient() {
        val reports = companyRoutes().filter(::isReport)
        assertTrue(reports.isNotEmpty())
        fun read(company: String, by: UUID) = reports.associate { route ->
            val page = answer(HttpMethod.valueOf(route.method), RouteSamples.fill(route.path, company), by)
            assertEquals(200, page.status, "${route.key} em $company")
            route.key to page.contentAsString
        }
        fun own() = read(Demo.COMPANY, Demo.administrator)
        fun other() = read(Demo.OTHER_COMPANY, Demo.otherAdministrator)
        val (before, otherBefore) = own() to other()
        val today = calendar.today(CompanyId(Demo.COMPANY))
        with(Bookkeeping(db, CompanyId(Demo.COMPANY))) {
            val account = financialAccount("Conta antiga do ensaio", today.withDayOfMonth(1).minusDays(1).toString(), "1000.00")
            financialAccount("Conta nova do ensaio", today.toString(), "50.00")
            val month = YearMonth.from(today).toString()
            val sale = title(RECEIVABLE, PartyId(Demo.customer), ChartAccountId(Demo.chartAccount), month, today.toString(), "70.00")
            settle(sale, today.toString(), account, "10.00", Bookkeeping.Extras(interest = "3.00", fine = "2.00", discount = "1.00"))
        }
        val (after, otherAfter) = own() to other()
        assertEquals(otherBefore, otherAfter, "o relatório conta um fato de outro cliente: falta a empresa no `where`")
        for ((route, text) in after) {
            assertNotEquals(before[route], text, "$route não mudou com os fatos novos de quem os lançou")
            assertEquals(emptySet<String>(), ids(text) intersect ids(otherAfter.getValue(route)), "$route mostra registro de outro cliente")
        }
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

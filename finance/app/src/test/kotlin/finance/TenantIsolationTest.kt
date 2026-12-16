package finance

import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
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
import java.util.Base64
import java.util.UUID

/** Dois clientes no mesmo banco: os dois grupos da demonstração, cada um com o próprio administrador. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantIsolationTest @Autowired constructor(private val mvc: MockMvc, private val db: JdbcTemplate) {
    private fun status(method: HttpMethod, path: String, by: UUID): Int = mvc.request(method, path) {
        with(Demo.token(by))
        if (method in listOf(HttpMethod.POST, HttpMethod.PUT)) {
            contentType = APPLICATION_JSON
            content =
                """{"name":"Intrusa","login":"intrusa","temporaryPassword":"senha-de-entrada-longa","revision":1,"rights":["parties.open"]}"""
        }
    }.andReturn().response.status

    /** Cada rota da administração de [company], com a conta [person] nas que pedem um id. */
    private fun administration(company: String, person: UUID): List<Pair<HttpMethod, String>> {
        val path = "/api/companies/$company/administration"
        return listOf("", "/history", "/people", "/people/$person").map { HttpMethod.GET to path + it } +
            listOf("people", "profiles").flatMap {
                listOf(
                    HttpMethod.POST to "$path/$it",
                    HttpMethod.PUT to "$path/$it/$person",
                    HttpMethod.DELETE to "$path/$it/$person?revision=1",
                )
            }
    }

    @Test fun anAdministratorOfOneClientReachesNothingOfTheOther() {
        for ((company, owner, stranger) in listOf(
            Triple(Demo.OTHER_COMPANY, Demo.otherAdministrator, Demo.administrator),
            Triple(Demo.COMPANY, Demo.administrator, Demo.otherAdministrator),
        )) {
            for ((method, path) in administration(company, owner)) assertEquals(403, status(method, path, stranger), "$method $path")
        }
    }

    @Test fun idsOfTheOtherClientAreNotFoundThroughTheOwnCompany() {
        val person = "/api/companies/${Demo.COMPANY}/administration/people/${Demo.otherAdministrator}"
        for ((method, path) in listOf(HttpMethod.GET to person, HttpMethod.PUT to person, HttpMethod.DELETE to "$person?revision=1")) {
            assertEquals(404, status(method, path, Demo.administrator), "$method $path")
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

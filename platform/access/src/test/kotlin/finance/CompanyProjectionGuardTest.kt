package finance

import finance.access.adapters.web.CompanyProjectionGuard
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.ScopedProjection
import finance.access.application.AuthorizationService
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerMapping

/** O guarda das rotas de empresa só converte: quem decide é a autorização, com o módulo declarado no controller. */
@Tag("unit")
class CompanyProjectionGuardTest {
    private val access = mock(AuthorizationService::class.java)
    private val guard = CompanyProjectionGuard(access)
    private val actor = Actor("https://login.example/realms/grupo", "ana")
    private val company = CompanyId("matriz")

    /** Controller sem `@CompanyRoutes`. */
    class Unmarked {
        fun raw() = Unit
    }

    @CompanyRoutes(CompanyModule.PARTIES)
    class Parties {
        fun raw() = Unit

        @ScopedProjection fun projected() = Unit
    }

    @CompanyRoutes(CompanyModule.ADMINISTRATION)
    class Administration {
        fun raw() = Unit
    }

    @BeforeEach fun signIn() {
        val jwt = Jwt.withTokenValue("t").header("alg", "none").issuer(actor.issuer).subject(actor.subject).build()
        SecurityContextHolder.getContext().authentication = JwtAuthenticationToken(jwt)
    }

    @AfterEach fun signOut() = SecurityContextHolder.clearContext()

    private fun run(controller: Any, method: String = "raw", variables: Any? = mapOf("company" to company.value)): Boolean {
        val request = MockHttpServletRequest().apply { setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, variables) }
        return guard.preHandle(request, MockHttpServletResponse(), HandlerMethod(controller, controller.javaClass.getMethod(method)))
    }

    @Test fun theControllerModuleGoesToTheWholeRecordsCheck() {
        val marked = listOf(Parties() to CompanyModule.PARTIES, Administration() to CompanyModule.ADMINISTRATION, Unmarked() to null)
        for ((controller, module) in marked) {
            assertTrue(run(controller))
            verify(access).requireWholeRecords(actor, company, module)
            clearInvocations(access)
        }
    }

    @Test fun withoutAnAccountOrACompanyInThePathTheRouteIsDenied() {
        for (variables in listOf(null, 42, emptyMap<String, String>(), mapOf("company" to 42))) {
            assertThrows<DomainError.Forbidden> { run(Parties(), variables = variables) }
        }
        signOut()
        assertThrows<DomainError.Forbidden> { run(Parties()) }
        verifyNoInteractions(access)
    }

    @Test fun explicitProjectionsOwnTheirChecksAndOtherHandlersPass() {
        assertTrue(run(Parties(), "projected"))
        assertTrue(guard.preHandle(MockHttpServletRequest(), MockHttpServletResponse(), Any()))
        verifyNoInteractions(access)
    }
}

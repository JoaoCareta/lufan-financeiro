package finance

import finance.access.domain.TenantAddress
import finance.access.domain.TenantLogin
import finance.access.domain.TenantLogins
import finance.access.domain.authUrlOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Login por cliente: qual cliente atende o endereço aberto e onde fica o login dele. */
@Tag("unit")
class TenantLoginsTest {
    private val acme = TenantAddress("acme.example", "Acme", "acme", "https://login.example/realms/acme")
    private val demo = TenantAddress("financeiro.example", "Demonstração", "demonstracao", "https://login.example/realms/demonstracao")
    private val demoLogin = TenantLogin("Demonstração", "demonstracao", "https://login.example", "financeiro-web")

    @Test fun theAddressChoosesItsClientIgnoringCase() {
        assertEquals(TenantLogin("Acme", "acme", "https://login.example"), TenantLogins.resolve("ACME.example", listOf(acme, demo), 2))
        assertNull(TenantLogins.resolve("outro.example", listOf(acme, demo), 2))
    }

    @Test fun aSingleClientAnswersAnyAddressButNotWhenAnotherIsSuspended() {
        assertEquals(demoLogin, TenantLogins.resolve("outro.example", listOf(demo), 1))
        assertEquals(demoLogin, TenantLogins.resolve("outro.example", listOf(demo.copy(host = null)), 1))
        assertNull(TenantLogins.resolve("outro.example", listOf(demo), 2))
        assertNull(TenantLogins.resolve("financeiro.example", emptyList(), 1))
    }

    @Test fun theLoginAddressIsTheIssuerWithoutTheRealm() {
        assertEquals("https://login.exemplo.com/auth", authUrlOf("https://login.exemplo.com/auth/realms/demonstracao", "demonstracao"))
        assertEquals("http://localhost:8081", authUrlOf("http://localhost:8081/realms/demonstracao", "demonstracao"))
    }

    @Test fun anIssuerThatDoesNotEndInTheRealmIsRefused() {
        val issuers = listOf(
            "https://login.exemplo.com/auth/realms/outro",
            "https://login.exemplo.com/auth/realms/demonstracao/",
            "https://login.exemplo.com/demonstracao",
            "",
        )
        for (issuer in issuers) {
            val failure = assertThrows<IllegalStateException>(issuer) { authUrlOf(issuer, "demonstracao") }
            assertEquals("Emissor fora do padrão do realm", failure.message)
        }
    }

    /** O cadastro errado de um cliente derruba o login dele, não o dos outros. */
    @Test fun aClientWithABrokenIssuerDoesNotStopTheOthers() {
        val broken = acme.copy(issuer = "https://login.example/acme")
        assertEquals(demoLogin, TenantLogins.resolve("financeiro.example", listOf(broken, demo), 2))
        assertThrows<IllegalStateException> { TenantLogins.resolve("acme.example", listOf(broken, demo), 2) }
    }
}

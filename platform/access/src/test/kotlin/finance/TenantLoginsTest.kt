package finance

import finance.access.domain.TenantAddress
import finance.access.domain.TenantLogin
import finance.access.domain.TenantLogins
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

/** Login por cliente: qual cliente atende o endereço aberto. */
@Tag("unit")
class TenantLoginsTest {
    private val acme = TenantAddress("acme.example", TenantLogin("Acme", "acme"))
    private val demo = TenantAddress("financeiro.example", TenantLogin("Demonstração", "demonstracao"))

    @Test fun theAddressChoosesItsClientIgnoringCase() {
        assertEquals(acme.login, TenantLogins.resolve("ACME.example", listOf(acme, demo), 2))
        assertNull(TenantLogins.resolve("outro.example", listOf(acme, demo), 2))
    }

    @Test fun aSingleClientAnswersAnyAddressButNotWhenAnotherIsSuspended() {
        assertEquals(demo.login, TenantLogins.resolve("outro.example", listOf(demo), 1))
        assertEquals(demo.login, TenantLogins.resolve("outro.example", listOf(demo.copy(host = null)), 1))
        assertNull(TenantLogins.resolve("outro.example", listOf(demo), 2))
        assertNull(TenantLogins.resolve("financeiro.example", emptyList(), 1))
    }

    @Test fun theWebClientIsTheSameInEveryRealm() = assertEquals("financeiro-web", acme.login.clientId)

    @Test fun theLoginCarriesTheShownNameAndTheRealm() = assertEquals("Demonstração" to "demonstracao", demo.login.name to demo.login.realm)
}

package finance.shared.web

import finance.shared.web.TestLogin.Companion.token
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken
import java.time.Instant

/** A API aceita só o token emitido para ela pelo login de um cliente ativo. */
@Tag("unit")
class TenantAuthenticationTest {
    private val issuer = "https://login.example/realms/acme"

    @Test fun onlyTokensIssuedForTheFinanceApiAreAccepted() {
        assertTrue(TenantAuthentication.forFinance(listOf("financeiro-api")))
        assertTrue(TenantAuthentication.forFinance(listOf("conta", "financeiro-api")))
        assertFalse(TenantAuthentication.forFinance(listOf("erp-api")))
        assertFalse(TenantAuthentication.forFinance(emptyList()))
        assertFalse(TenantAuthentication.forFinance(null))
    }

    /** Bem assinado não basta: a outra API, o vencido e o de outro emissor são recusados pelo validador do realm. */
    @Test fun aWellSignedTokenStillNeedsTheAudienceTheIssuerAndToBeInForce() = TestLogin().use { login ->
        val manager = TenantAuthentication { login.jwks }.resolve(issuer)
        assertTrue(manager.authenticate(BearerTokenAuthenticationToken(token(issuer))).isAuthenticated)
        val refused = mapOf(
            "outra API" to token(issuer, audience = "erp-api"),
            // A folga do relógio é de 60 segundos: cinco minutos não cabem nela.
            "vencido" to token(issuer, expiresAt = Instant.now().minusSeconds(300)),
            "outro emissor" to token("https://login.example/realms/outro"),
        )
        for ((reason, token) in refused) {
            assertThrows<InvalidBearerTokenException>(reason) { manager.authenticate(BearerTokenAuthenticationToken(token)) }
        }
    }

    @Test fun anUnknownOrSuspendedIssuerIsRefused() {
        assertThrows<InvalidBearerTokenException> { TenantAuthentication { null }.resolve(issuer) }
    }
}

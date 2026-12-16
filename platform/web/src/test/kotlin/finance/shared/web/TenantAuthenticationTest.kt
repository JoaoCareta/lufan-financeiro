package finance.shared.web

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.authentication.AuthenticationServiceException
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.time.Duration
import java.time.Instant
import java.util.Date

/** A API aceita só o token emitido para ela pelo login de um cliente ativo. */
@Tag("unit")
class TenantAuthenticationTest {
    private val issuer = "https://login.example/realms/acme"
    private val key = RSAKeyGenerator(2048).keyID("chave").generate()

    @Test fun onlyTokensIssuedForTheFinanceApiAreAccepted() {
        assertTrue(TenantAuthentication.forFinance(listOf("financeiro-api")))
        assertTrue(TenantAuthentication.forFinance(listOf("conta", "financeiro-api")))
        assertFalse(TenantAuthentication.forFinance(listOf("erp-api")))
        assertFalse(TenantAuthentication.forFinance(emptyList()))
        assertFalse(TenantAuthentication.forFinance(null))
    }

    /** Bem assinado não basta: a outra API, o vencido e o de outro emissor são recusados pelo validador do realm. */
    @Test fun aWellSignedTokenStillNeedsTheAudienceTheIssuerAndToBeInForce() {
        val keys = JWKSet(key.toPublicJWK()).toString().toByteArray()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/certs") { exchange ->
            exchange.sendResponseHeaders(200, keys.size.toLong())
            exchange.responseBody.use { it.write(keys) }
        }
        server.start()
        try {
            val manager = TenantAuthentication { "http://localhost:${server.address.port}/certs" }.resolve(issuer)
            assertTrue(manager.authenticate(BearerTokenAuthenticationToken(token())).isAuthenticated)
            val refused = mapOf(
                "outra API" to token(audience = "erp-api"),
                // A folga do relógio é de 60 segundos: cinco minutos não cabem nela.
                "vencido" to token(expiresAt = Instant.now().minusSeconds(300)),
                "outro emissor" to token(issuer = "https://login.example/realms/outro"),
            )
            for ((reason, token) in refused) {
                assertThrows<InvalidBearerTokenException>(reason) { manager.authenticate(BearerTokenAuthenticationToken(token)) }
            }
        } finally {
            server.stop(0)
        }
    }

    /**
     * O login que aceita a conexão e não responde não segura o pedido. A falha é do serviço, e não do token: a resposta não é
     * 401, que encerraria a sessão na tela.
     */
    @Test fun aSilentLoginDoesNotHoldTheRequest() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { silent ->
            val manager = TenantAuthentication { "http://localhost:${silent.localPort}/certs" }.resolve(issuer)
            assertTimeoutPreemptively(Duration.ofSeconds(10)) {
                assertThrows<AuthenticationServiceException> { manager.authenticate(BearerTokenAuthenticationToken(token())) }
            }
        }
    }

    @Test fun anUnknownOrSuspendedIssuerIsRefused() {
        assertThrows<InvalidBearerTokenException> { TenantAuthentication { null }.resolve(issuer) }
    }

    private fun token(
        audience: String = "financeiro-api",
        issuer: String = this.issuer,
        expiresAt: Instant = Instant.now().plusSeconds(60),
    ): String {
        val claims = JWTClaimsSet.Builder().issuer(issuer).subject("ana").audience(audience).expirationTime(Date.from(expiresAt)).build()
        return SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.keyID).build(), claims)
            .apply { sign(RSASSASigner(key)) }.serialize()
    }
}

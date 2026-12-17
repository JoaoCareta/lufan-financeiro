package finance.shared.web

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.concurrent.Executors

/** Um login de teste: assina os tokens e publica as chaves, com o status e a demora que o teste pedir. */
internal class TestLogin(status: Int = 200, delay: Duration = Duration.ZERO) : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = Executors.newVirtualThreadPerTaskExecutor()
        createContext("/certs") { exchange ->
            Thread.sleep(delay)
            exchange.use {
                it.sendResponseHeaders(status, 0)
                it.responseBody.write(KEYS)
            }
        }
        start()
    }
    val jwks = "http://localhost:${server.address.port}/certs"

    override fun close() = server.stop(0)

    companion object {
        private val KEY = RSAKeyGenerator(2048).keyID("chave").generate()
        private val KEYS = JWKSet(KEY.toPublicJWK()).toString().toByteArray()

        fun token(issuer: String, audience: String = "financeiro-api", expiresAt: Instant = Instant.now().plusSeconds(60)): String {
            val claims = JWTClaimsSet.Builder().issuer(issuer).subject("ana").audience(audience).expirationTime(Date.from(expiresAt))
            return SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.keyID).build(), claims.build())
                .apply { sign(RSASSASigner(KEY)) }.serialize()
        }
    }
}

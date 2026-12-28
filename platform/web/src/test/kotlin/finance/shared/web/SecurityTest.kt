package finance.shared.web

import finance.shared.web.TestLogin.Companion.token
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

private const val REALMS = "https://login.example/realms/"
private const val SECRET = "detalhe interno"

/**
 * Quanto o teste espera por uma resposta. O login mudo gasta de propósito os 4 segundos da API, e uma máquina ocupada soma os dela. Fica
 * abaixo dos 30 segundos que o login seguraria sem o limite da API: com eles, o teste reprova.
 */
private val PATIENCE = Duration.ofSeconds(25)

/**
 * O que a API responde a quem chega com e sem token, num servidor de verdade: o MockMvc não faz o repasse da falha para `/error`.
 * O 401 encerra a sessão na tela e leva junto o que a pessoa digitou, então só o token recusado pode recebê-lo.
 */
@Tag("unit")
@ExtendWith(OutputCaptureExtension::class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, classes = [SecurityTest.Api::class])
class SecurityTest @Autowired constructor(@param:Value("\${local.server.port}") private val port: Int) {
    /** A falha original não diz de que login é ("Malformed Jwk set"): o aviso no log leva o endereço das chaves. */
    @Test fun theLoginOutOfReachIsAnOutageAndNotTheEndOfTheSession(output: CapturedOutput) {
        for (login in listOf("mudo", "lento", "com-erro", "fechado")) {
            val response = get("/api/probe", token(REALMS + login))
            assertEquals(503, response.statusCode(), login)
            assertEquals("""{"error":"O login não respondeu. Tente de novo em instantes."}""", response.body(), login)
            assertEquals("application/json;charset=UTF-8", response.headers().firstValue("Content-Type").get(), login)
            assertTrue("Login fora de alcance: ${Api().issuers().jwks(REALMS + login)}: " in output.out, login)
        }
    }

    @Test fun anUnexpectedFailureIsNotTheEndOfTheSessionEither() {
        for ((path, login) in listOf("/api/broken" to "no-ar", "/api/probe" to "sem-banco")) {
            val response = get(path, token(REALMS + login))
            assertEquals(500, response.statusCode(), path)
            assertFalse(SECRET in response.body(), path)
        }
    }

    @Test fun onlyAValidTokenGetsIn() {
        assertEquals("ok", get("/api/probe", token(REALMS + "no-ar")).body())
        val refused = mapOf(
            "sem token" to null,
            "ilegível" to "lixo",
            "vencido" to token(REALMS + "no-ar", expiresAt = Instant.now().minusSeconds(300)),
            "outra API" to token(REALMS + "no-ar", audience = "erp-api"),
            "outro emissor" to token(REALMS + "desconhecido"),
        )
        for ((reason, token) in refused) assertRefused(get("/api/probe", token), reason)
    }

    /** Só o servidor repassa uma falha para `/error`; pedido de fora, o endereço é como qualquer outro. */
    @Test fun theErrorAddressIsNotOpen() {
        for (path in listOf("/error", "/error?trace=true&message=true", "/api/broken", "/api/desconhecida")) assertRefused(get(path), path)
    }

    private fun assertRefused(response: HttpResponse<String>, reason: String) {
        assertEquals(401, response.statusCode(), reason)
        assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").get(), reason)
        assertEquals("", response.body(), reason)
    }

    private fun get(path: String, token: String? = null): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI("http://localhost:$port$path")).timeout(PATIENCE)
        token?.let { request.header("Authorization", "Bearer $it") }
        return HttpClient.newHttpClient().use { it.send(request.build(), HttpResponse.BodyHandlers.ofString()) }
    }

    @Configuration
    @EnableAutoConfiguration(exclude = [DataSourceAutoConfiguration::class])
    @Import(Security::class, ErrorHandler::class)
    class Api {
        @Bean fun issuers() = TrustedIssuers { issuer ->
            when (issuer.removePrefix(REALMS)) {
                "no-ar" -> online.jwks
                "lento" -> slow.jwks
                "com-erro" -> failing.jwks
                "mudo" -> "http://localhost:${silent.localPort}/certs"
                "fechado" -> "http://localhost:$closedPort/certs"
                "sem-banco" -> error(SECRET)
                else -> null
            }
        }

        @RestController
        class Probe {
            @GetMapping("/api/probe")
            fun probe() = "ok"

            @GetMapping("/api/broken")
            fun broken(): String = error(SECRET)
        }
    }

    companion object {
        private val online = TestLogin()
        private val slow = TestLogin(delay = Duration.ofSeconds(6))
        private val failing = TestLogin(status = 503)

        /** Aceita a conexão e nunca responde. */
        private val silent = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        private val closedPort = ServerSocket(0).use { it.localPort }

        @JvmStatic @AfterAll
        fun close() = listOf(online, slow, failing, silent).forEach { it.close() }
    }
}

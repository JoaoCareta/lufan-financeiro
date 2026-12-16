package finance.shared.web

import jakarta.servlet.DispatcherType
import jakarta.servlet.Filter
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.AuthenticationManagerResolver
import org.springframework.security.authentication.AuthenticationServiceException
import org.springframework.security.authentication.ProviderManager
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jwt.JwtClaimNames
import org.springframework.security.oauth2.jwt.JwtClaimValidator
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.client.RestTemplate
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/** Emissores aceitos: os dos clientes ativos, cada um com o endereço das suas chaves. */
fun interface TrustedIssuers {
    /** Endereço das chaves do emissor, ou nulo para emissor desconhecido ou cliente suspenso. */
    fun jwks(issuer: String): String?
}

/**
 * Cada cliente entra pelo próprio realm. O emissor do token escolhe o validador, consultado a cada requisição: um cliente
 * suspenso perde o acesso na hora. O validador exige o emissor exato, a audiência [forFinance] e a assinatura das chaves
 * daquele realm.
 */
class TenantAuthentication(private val issuers: TrustedIssuers) : AuthenticationManagerResolver<String> {
    private val managers = ConcurrentHashMap<Pair<String, String>, AuthenticationManager>()
    private val keys = RestTemplate(
        SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(KEYS_TIMEOUT)
            setReadTimeout(KEYS_TIMEOUT)
        },
    )

    override fun resolve(issuer: String): AuthenticationManager {
        val jwks = issuers.jwks(issuer) ?: throw InvalidBearerTokenException("Emissor não aceito")
        return managers.computeIfAbsent(issuer to jwks) {
            val decoder = NimbusJwtDecoder.withJwkSetUri(jwks).restOperations(keys).build()
            decoder.setJwtValidator(
                DelegatingOAuth2TokenValidator(
                    JwtValidators.createDefaultWithIssuer(issuer),
                    JwtClaimValidator<List<String>?>(JwtClaimNames.AUD, ::forFinance),
                ),
            )
            val login = ProviderManager(JwtAuthenticationProvider(decoder))
            AuthenticationManager { token ->
                try {
                    login.authenticate(token)
                } catch (outage: AuthenticationServiceException) {
                    // A falha original nem sempre diz de que login é, e quem opera precisa saber.
                    throw AuthenticationServiceException("$jwks: ${outage.message}", outage)
                }
            }
        }
    }

    companion object {
        private const val AUDIENCE = "financeiro-api"

        /** Limite para conectar e para ler as chaves: o padrão, de 30 segundos cada, seguraria o pedido com o login mudo. */
        private val KEYS_TIMEOUT: Duration = Duration.ofSeconds(4)

        /** Só tokens emitidos para a API do Financeiro; um token sem audiência é recusado. */
        fun forFinance(audience: List<String>?): Boolean = audience.orEmpty().contains(AUDIENCE)
    }
}

private val log = LoggerFactory.getLogger(Security::class.java)

/** Sem as chaves do login não dá para conferir o token: a falha é do serviço (503), e não da pessoa (401). */
private val loginOutage = Filter { request, response, chain ->
    try {
        chain.doFilter(request, response)
    } catch (outage: AuthenticationServiceException) {
        log.warn("Login fora de alcance: {}", outage.message)
        (response as HttpServletResponse).status = HttpStatus.SERVICE_UNAVAILABLE.value()
        response.contentType = "application/json;charset=UTF-8"
        response.writer.write("""{"error":"O login não respondeu. Tente de novo em instantes."}""")
    }
}

/**
 * API sem sessão, autenticada por JWT do provedor OIDC; só as [PUBLIC_ROUTES] são abertas.
 * O 401 responde só `Bearer`: o padrão do Spring anexa o endereço de metadados montado com o host interno da API.
 */
@Configuration
class Security {
    @Bean
    fun filterChain(http: HttpSecurity, issuers: TrustedIssuers): SecurityFilterChain = http
        .csrf { it.disable() }
        .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
        .authorizeHttpRequests {
            // O repasse de uma falha para `/error`, que só o servidor faz. Sem isto, a falha de antes de a pessoa ser reconhecida,
            // como a do banco ao procurar o emissor, sairia como 401, que encerra a sessão na tela.
            it.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
            it.requestMatchers(*PUBLIC_ROUTES.toTypedArray()).permitAll().anyRequest().authenticated()
        }
        .addFilterBefore(loginOutage, BearerTokenAuthenticationFilter::class.java)
        .oauth2ResourceServer {
            it.authenticationManagerResolver(JwtIssuerAuthenticationManagerResolver(TenantAuthentication(issuers)))
            it.authenticationEntryPoint { _, response, _ ->
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                response.status = HttpStatus.UNAUTHORIZED.value()
            }
        }
        .build()
}

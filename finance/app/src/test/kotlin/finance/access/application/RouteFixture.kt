package finance.access.application

import finance.access.api.Authorizer
import finance.access.api.Permission
import finance.access.domain.UnkeyedFixture
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

/**
 * Exemplo ruim do `HarnessSelfTest`: controller fora do adaptador web, rota de empresa sem `@CompanyRoutes`, sem autorização
 * recebendo o enum direto, lendo o token e lançando a resposta HTTP. O perfil, que nunca é ligado, tira o controller do contexto
 * Spring dos testes de integração.
 * A rota `gated` é o exemplo bom: autoriza dentro de uma lambda.
 */
@Profile("harness-fixture")
@RestController
@RequestMapping("/api/companies/{company}/route-fixture")
class RouteFixture(private val authorizer: Authorizer) {
    @GetMapping
    fun list(@RequestParam kind: UnkeyedFixture): String = kind.toString()

    @GetMapping("/gated")
    fun gated(actor: Actor, @PathVariable company: String): String =
        later { authorizer.scope(actor, Permission.PARTIES_OPEN, CompanyId(company)).toString() }

    fun refused(): Nothing = throw ResponseStatusException(HttpStatus.FORBIDDEN)

    fun subject(token: Jwt): String = token.subject

    private fun later(read: () -> String) = read()
}

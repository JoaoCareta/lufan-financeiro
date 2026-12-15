package finance

import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import finance.shared.web.ErrorBody
import finance.shared.web.ErrorHandler
import finance.shared.web.currentActor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken

/** O que cada falha do domínio vira em HTTP, sem repetir o texto interno de uma biblioteca. */
@Tag("unit")
class WebErrorsTest {
    @Test fun malformedInputGetsAFixedMessage() {
        assertEquals(ErrorBody("Dados inválidos."), ErrorHandler().invalid())
    }

    /** A chave única violada é um 409 de mensagem fixa, não um 500 que cita a chave. */
    @Test fun aDuplicateKeyIsAConflictThatDoesNotQuoteTheKey() {
        val response = ErrorHandler().duplicate()
        assertEquals(409, response.statusCode.value())
        assertEquals(ErrorBody("Já existe um cadastro com esses dados."), response.body)
    }

    /** A negativa vai sem corpo: não diz se a empresa, o recurso ou a ação existem. */
    @Test fun eachDomainErrorHasItsStatusAndTheDenialHasNoBody() {
        val status = { error: DomainError -> ErrorHandler().domain(error).statusCode.value() }
        assertEquals(400, status(DomainError.Invalid("Nome inválido")))
        assertEquals(403, status(DomainError.Forbidden()))
        assertEquals(404, status(DomainError.NotFound("Pessoa não encontrada")))
        assertEquals(409, status(DomainError.Conflict("Login em uso")))
        assertEquals(503, status(DomainError.Unavailable("Diretório fora do ar")))
        assertNull(ErrorHandler().domain(DomainError.Forbidden()).body)
    }

    /** Sem o assunto, o token não diz de quem é: a conta é negada, e não um erro do servidor. */
    @Test fun theActorComesFromTheTokenAndWithoutASubjectItIsDenied() {
        val token = Jwt.withTokenValue("t").header("alg", "none").issuer("https://login.example/realms/acme")
        fun authenticated(jwt: Jwt) = SecurityContextHolder.getContext().run { authentication = JwtAuthenticationToken(jwt) }
        try {
            assertThrows<DomainError.Forbidden> { currentActor() }
            authenticated(token.subject("ana").build())
            assertEquals(Actor("https://login.example/realms/acme", "ana"), currentActor())
            authenticated(token.claims { it.remove("sub") }.build())
            assertThrows<DomainError.Forbidden> { currentActor() }
        } finally {
            SecurityContextHolder.clearContext()
        }
    }

    /** Toda recusa do domínio chega à tela como frase, com ponto final uma vez só. */
    @Test fun everyRefusalEndsWithAFullStop() {
        val handler = ErrorHandler()
        assertEquals(ErrorBody("Login em uso."), handler.domain(DomainError.Conflict("Login em uso")).body)
        assertEquals(ErrorBody("Pessoa não encontrada."), handler.domain(DomainError.NotFound("Pessoa não encontrada")).body)
        val stale = "O cadastro foi alterado. Atualize a página."
        assertEquals(ErrorBody(stale), handler.domain(DomainError.Invalid(stale)).body)
    }
}

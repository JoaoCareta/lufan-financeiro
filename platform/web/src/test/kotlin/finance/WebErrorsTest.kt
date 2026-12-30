package finance

import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import finance.shared.web.ErrorBody
import finance.shared.web.ErrorHandler
import finance.shared.web.currentActor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.dao.CannotAcquireLockException
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver
import java.net.URI
import java.time.LocalDate

/** O que cada falha do domínio vira em HTTP, sem repetir o texto interno de uma biblioteca. */
@Tag("unit")
@ExtendWith(OutputCaptureExtension::class)
class WebErrorsTest {
    /** O 400 também esconderia um erro nosso: o tipo e o lugar dele vão para o log, sem a mensagem, que pode repetir o que foi digitado. */
    @Test fun malformedInputGetsAFixedMessageAndItsKindGoesToTheLog(output: CapturedOutput) {
        val error = assertThrows<IllegalArgumentException> { URI.create("endereço digitado") }
        assertEquals(ErrorBody("Dados inválidos."), ErrorHandler().invalid(error))
        assertTrue("Pedido recusado como inválido: java.lang.IllegalArgumentException em java.base/java.net.URI.create" in output.out)
        assertFalse("digitado" in output.out)
    }

    /** Os filtros de uma lista chegam juntos num objeto, e o que não se lê neles é o mesmo 400 de um parâmetro solto. */
    @Test fun aFilterThatCannotBeReadGetsTheFixedMessage() {
        val mvc = MockMvcBuilders.standaloneSetup(Filtered()).setControllerAdvice(ErrorHandler()).build()
        assertEquals(200, mvc.perform(get("/filtered?day=2027-01-31")).andReturn().response.status)
        val refused = mvc.perform(get("/filtered?day=ontem")).andReturn().response
        assertEquals(400 to """{"error":"Dados inválidos."}""", refused.status to refused.getContentAsString(Charsets.UTF_8))
    }

    private class Filters {
        @field:DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        var day: LocalDate? = null
    }

    @RestController
    private class Filtered {
        @GetMapping("/filtered")
        fun list(@ModelAttribute filters: Filters) = "${filters.day}"
    }

    /** A chave única violada é um 409 de mensagem fixa, não um 500 que cita a chave. */
    @Test fun aDuplicateKeyIsAConflictThatDoesNotQuoteTheKey() {
        val response = ErrorHandler().duplicate()
        assertEquals(409, response.statusCode.value())
        assertEquals(ErrorBody("Já existe um cadastro com esses dados."), response.body)
    }

    /** A trava que o banco não deu, como a do impasse entre duas gravações, pede para tentar de novo; o erro do banco só vai ao log. */
    @Test fun aLockFailureAsksToTryAgain(output: CapturedOutput) {
        val error = CannotAcquireLockException("Deadlock found when trying to get lock")
        val method = ExceptionHandlerMethodResolver(ErrorHandler::class.java).resolveMethod(error)
        val response = checkNotNull(method) { "Falha de trava sem tratamento" }.invoke(ErrorHandler(), error) as ResponseEntity<*>
        assertEquals(503, response.statusCode.value())
        assertEquals(ErrorBody("Outra pessoa está gravando os mesmos dados; tente de novo."), response.body)
        assertTrue("WARN" in output.out && "Deadlock found" in output.out, output.out)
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

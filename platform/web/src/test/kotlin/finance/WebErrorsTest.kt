package finance

import finance.shared.kernel.DomainError
import finance.shared.web.ErrorBody
import finance.shared.web.ErrorHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

/** A recusa de uma entrada malformada não repete o texto interno da biblioteca. */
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

    /** Toda recusa do domínio chega à tela como frase, com ponto final uma vez só. */
    @Test fun everyRefusalEndsWithAFullStop() {
        val handler = ErrorHandler()
        assertEquals(ErrorBody("Login em uso."), handler.domain(DomainError.Conflict("Login em uso")).body)
        assertEquals(ErrorBody("Pessoa não encontrada."), handler.domain(DomainError.NotFound("Pessoa não encontrada")).body)
        val stale = "O cadastro foi alterado. Atualize a página."
        assertEquals(ErrorBody(stale), handler.domain(DomainError.Invalid(stale)).body)
    }
}

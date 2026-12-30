package finance.shared.web

import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import finance.shared.kernel.Text
import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.dao.PessimisticLockingFailureException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.validation.BindException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

/** Corpo de erro do contrato: a mensagem vai para a tela como frase, com ponto final ([Text.sentence]). */
data class ErrorBody(val error: String?)

private fun refusal(message: String?) = ErrorBody(message?.let(Text::sentence))

/** Traduz as falhas do domínio para HTTP. O domínio não conhece status nem cabeçalhos. */
@RestControllerAdvice
class ErrorHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(DomainError::class)
    fun domain(error: DomainError): ResponseEntity<ErrorBody> = when (error) {
        is DomainError.Invalid -> ResponseEntity.status(HttpStatus.BAD_REQUEST).body(refusal(error.message))
        is DomainError.NotFound -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(refusal(error.message))
        is DomainError.Conflict -> ResponseEntity.status(HttpStatus.CONFLICT).body(refusal(error.message))
        is DomainError.Unavailable -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(refusal(error.message))
        // A negativa não revela se a empresa, o recurso ou a ação existem.
        is DomainError.Forbidden -> ResponseEntity.status(HttpStatus.FORBIDDEN).build()
    }

    /**
     * Entradas malformadas detectadas por bibliotecas, como uma conversão de texto em número ou um parâmetro que faltou no
     * endereço. A mensagem é fixa: o texto da biblioteca (`No enum constant…`, `Invalid UUID string…`) expõe detalhes internos.
     * O log recebe o tipo e o lugar do erro, porque um engano nosso também cai aqui; o texto não, que pode repetir o digitado.
     */
    @ExceptionHandler(
        IllegalArgumentException::class,
        HttpMessageNotReadableException::class,
        MethodArgumentTypeMismatchException::class,
        MissingServletRequestParameterException::class,
        BindException::class,
    )
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun invalid(error: Exception): ErrorBody {
        log.warn("Pedido recusado como inválido: {} em {}", error.javaClass.name, error.stackTrace.firstOrNull())
        return refusal(INVALID_INPUT)
    }

    /**
     * Rede de segurança: a chave única que a regra do domínio não previu é um conflito, e não um erro do servidor. A
     * mensagem é fixa, sem a chave nem o valor que o banco cita.
     */
    @ExceptionHandler(DuplicateKeyException::class)
    fun duplicate(): ResponseEntity<ErrorBody> = ResponseEntity.status(HttpStatus.CONFLICT).body(refusal(DUPLICATE))

    /**
     * O impasse entre duas gravações: o banco desfez esta inteira, nada foi gravado nele, e repetir é seguro. O aviso no log mostra
     * qual comando esperava, para uma ordem de travas nova não passar despercebida (ADR 0009). A espera esgotada por uma trava e o
     * limite de 30 segundos por consulta não chegam aqui: continuam em 500.
     */
    @ExceptionHandler(PessimisticLockingFailureException::class)
    fun locked(error: PessimisticLockingFailureException): ResponseEntity<ErrorBody> {
        log.warn("O banco não deu a trava e desfez a transação", error)
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(refusal(LOCKED))
    }

    private companion object {
        const val INVALID_INPUT = "Dados inválidos"
        const val DUPLICATE = "Já existe um cadastro com esses dados"
        const val LOCKED = "Outra pessoa está gravando os mesmos dados; tente de novo"
    }
}

/** Conta autenticada da requisição corrente; sem conta ou sem o assunto no token, a negativa. */
fun currentActor(): Actor {
    val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt ?: throw DomainError.Forbidden()
    return Actor(jwt.issuer.toString(), jwt.subject ?: throw DomainError.Forbidden())
}

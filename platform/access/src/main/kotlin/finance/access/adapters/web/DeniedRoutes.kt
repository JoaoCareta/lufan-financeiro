package finance.access.adapters.web

import finance.access.application.DenialAudit
import finance.access.domain.AccessDenied
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestControllerAdvice

/**
 * Grava a negativa que chega à borda da rota e responde 403 sem corpo, antes do tratamento comum dos erros. Aqui a transação
 * do comando já terminou e devolveu a conexão: gravar de dentro dela pediria uma segunda conexão, e tantas negativas
 * simultâneas quantas as conexões do pool parariam a API, cada uma à espera das outras.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
class DeniedRoutes(private val denials: DenialAudit) {
    @ExceptionHandler
    @ResponseStatus(HttpStatus.FORBIDDEN)
    fun denied(denial: AccessDenied) = denials.record(denial)
}

package finance.shared.web

import finance.shared.adapters.persistence.DatabaseStatus
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Indica se o processo recebeu a configuração do diretório de identidades, sem contatá-lo. */
interface DirectoryStatus {
    val configured: Boolean
}

/**
 * Sinal de prontidão usado pelo deploy. A rota pública diz só se a API está pronta; o detalhe
 * (migrações e diretório) fica na rota autenticada, para não expor o estado interno a qualquer um.
 */
@RestController
class Readiness(private val database: DatabaseStatus, private val directory: DirectoryStatus) {
    @PublicRoute
    @GetMapping("/api/ready")
    fun ready(): ResponseEntity<Map<String, Boolean>> {
        val ready = directory.configured && database.ready()
        return ResponseEntity.status(if (ready) HttpStatus.OK else HttpStatus.SERVICE_UNAVAILABLE).body(mapOf("ready" to ready))
    }

    @SignedInRoute
    @GetMapping("/api/ready/detail")
    fun detail() = mapOf("migrations" to database.applied, "directoryConfigured" to directory.configured)
}

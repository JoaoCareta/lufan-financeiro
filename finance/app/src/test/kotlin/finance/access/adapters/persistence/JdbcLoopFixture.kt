package finance.access.adapters.persistence

import finance.shared.adapters.persistence.IN_CHUNK
import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.placeholders
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

/**
 * Exemplo ruim do `HarnessSelfTest`: no repositório, uma leitura por elemento, pelo `JdbcTemplate` e pelo `one`, que o
 * teto do `noQueryPerRow` não vê com uma ou duas linhas. O lote do `IN_CHUNK` lê um lote inteiro por volta e fica de fora.
 */
class JdbcLoopFixture(private val jdbc: JdbcTemplate) {
    fun perRow(ids: List<UUID>) = ids.map { jdbc.queryForList("select name from account where id=?", it) }

    fun counted(ids: List<UUID>) = ids.map { jdbc.one("select count(*) from account where id=?", Int::class.java, it) }

    fun batched(ids: List<UUID>) = ids.chunked(IN_CHUNK).flatMap { chunk ->
        jdbc.queryForList("select name from account where id in (${placeholders(chunk)})", *chunk.toTypedArray())
    }
}

package finance.shared.adapters.persistence

import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import org.springframework.jdbc.core.JdbcOperations
import org.springframework.jdbc.core.RowMapper
import java.util.UUID

/**
 * Consulta que sempre devolve um valor (`count(*)`, `coalesce`, linha recém-gravada ou travada).
 * O projeto não usa `!!`: um nulo aqui é invariante quebrada e falha com a consulta na mensagem.
 */
fun <T : Any> JdbcOperations.one(sql: String, type: Class<T>, vararg args: Any?): T =
    checkNotNull(queryForObject(sql, type, *args)) { "Consulta sem valor: $sql" }

/** Linha que sempre existe (recém-gravada ou travada); nenhuma ou mais de uma é invariante quebrada. */
fun <T : Any> JdbcOperations.one(sql: String, mapper: RowMapper<T>, vararg args: Any?): T = query(sql, mapper, *args).single()

/**
 * Monta o registro gravado [id] pelas fábricas do domínio. A recusa de uma delas aqui é dado gravado fora da regra, e não entrada
 * inválida: falha no servidor em vez de virar uma resposta 400 na leitura. A regra que aperta vem com a migração dos dados.
 */
inline fun <T> rehydrated(id: Any, read: () -> T): T = try {
    read()
} catch (refusal: DomainError) {
    throw IllegalStateException("O registro $id foi gravado fora da regra", refusal)
}

/** Ids por consulta num `in (...)` com parâmetros; não tem relação com o tamanho da página. */
const val IN_CHUNK = 500

/**
 * Comparação de texto sem diferenciar caixa nem acento, para buscar e para ordenar nomes. As colunas são binárias: sem isto,
 * "Ângela" viria depois de "Zuleide". A paginação por chave usa a mesma na ordem e na comparação com o cursor.
 */
const val ALPHABETICAL = "collate utf8mb4_unicode_ci"

/** Os `?` de um `in (...)`, um por valor. */
fun placeholders(values: Collection<*>): String = values.joinToString(",") { "?" }

/**
 * O nome dos registros de [ids] que são da [company], numa consulta só. Cada um dos [selects] devolve o id e o nome, e acaba no `from` de
 * uma tabela com as colunas `company_id` e `id`.
 */
fun JdbcOperations.namesOf(company: CompanyId, ids: Set<UUID>, vararg selects: String): Map<UUID, String> =
    ids.chunked(IN_CHUNK).flatMap { chunk ->
        query(
            selects.joinToString(" union all ") { "$it where company_id=? and id in (${placeholders(chunk)})" },
            { row, _ -> row.getObject(1, UUID::class.java) to row.getString(2) },
            *selects.flatMap { listOf<Any>(company.value) + chunk }.toTypedArray(),
        )
    }.toMap()

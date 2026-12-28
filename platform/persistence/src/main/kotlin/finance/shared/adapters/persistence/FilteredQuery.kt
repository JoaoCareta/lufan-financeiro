package finance.shared.adapters.persistence

import finance.shared.kernel.Page
import finance.shared.kernel.pageCursor
import java.util.Base64
import java.util.UUID

/**
 * Consulta com filtros opcionais e paginação por chave: cada filtro só entra quando tem valor, com os argumentos na ordem
 * do texto, e [page] fecha com a ordem e o limite.
 */
class FilteredQuery(select: String, vararg first: Any) {
    private val sql = StringBuilder(select)
    private val args = first.toMutableList()

    /** ` and [condition]` com o [value], quando há valor. */
    fun and(condition: String, value: Any?): FilteredQuery = andAll(condition, value?.let { listOf(it) })

    /** ` and [condition]` com os [values], quando há valores (a posição depois da página anterior, por exemplo). */
    fun andAll(condition: String, values: List<Any>?): FilteredQuery = apply {
        if (values == null) return@apply
        sql.append(" and ").append(condition)
        args.addAll(values)
    }

    /**
     * ` and [column]` contém o [text], quando há texto, pela comparação [ALPHABETICAL] ("sao jorge" acha "São Jorge"). O `%`, o
     * `_` e o `\` digitados são texto.
     */
    fun containing(column: String, text: String?): FilteredQuery = and(contains(column), text?.let(::pattern))

    /** Como [containing], com ao menos uma das [columns] contendo o seu próprio texto; a coluna sem texto fica fora da busca. */
    fun containingAny(vararg columns: Pair<String, String?>): FilteredQuery {
        val searched = columns.mapNotNull { (column, text) -> text?.let { contains(column) to pattern(it) } }
        return andAll(searched.joinToString(" or ", "(", ")") { it.first }, searched.map { it.second }.ifEmpty { null })
    }

    private fun contains(column: String) = "$column $ALPHABETICAL like ?"

    private fun pattern(text: String) = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    /** A mesma consulta sem página, para os totais. */
    fun whole(): Pair<String, Array<Any>> = sql.toString() to args.toTypedArray()

    /** O texto e os argumentos, com ` order by [order] limit ?` e o [limit] por último. */
    fun page(order: String, limit: Int): Pair<String, Array<Any>> = "$sql order by $order limit ?" to (args + limit).toTypedArray()

    /**
     * Página em ordem alfabética da coluna [name], com a coluna [id] no desempate, a partir do [cursor] que [nameCursor] montou.
     * Busca uma linha além da página, como a [Page] espera.
     */
    fun pageByName(name: String, id: String, cursor: String?): Pair<String, Array<Any>> {
        val after = pageCursor(cursor, 2) { listOf(String(Base64.getUrlDecoder().decode(it[0])), UUID.fromString(it[1])) }
        return andAll("($name $ALPHABETICAL,$id)>(?,?)", after).page("$name $ALPHABETICAL,$id", Page.SIZE + 1)
    }
}

/** O cursor de [FilteredQuery.pageByName] depois desta linha. O nome vai em Base64: ele pode conter o separador `~`. */
fun nameCursor(name: String, id: UUID): List<Any> = listOf(Base64.getUrlEncoder().withoutPadding().encodeToString(name.toByteArray()), id)

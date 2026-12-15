package finance.shared.adapters.persistence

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
     * ` and [column]` contém o [text], quando há texto, sem diferenciar caixa nem acento ("sao jorge" acha "São Jorge"). As
     * colunas são binárias: sem o `collate`, a comparação seria exata. O `%`, o `_` e o `\` digitados são texto.
     */
    fun containing(column: String, text: String?): FilteredQuery = and(
        "$column collate utf8mb4_unicode_ci like ?",
        text?.let { "%" + it.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%" },
    )

    /** O texto e os argumentos, com ` order by [order] limit ?` e o [limit] por último. */
    fun page(order: String, limit: Int): Pair<String, Array<Any>> = "$sql order by $order limit ?" to (args + limit).toTypedArray()
}

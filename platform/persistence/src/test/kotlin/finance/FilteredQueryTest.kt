package finance

import finance.shared.adapters.persistence.FilteredQuery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

/** A consulta paginada por chave só leva os filtros que têm valor, na ordem do texto. */
@Tag("unit")
class FilteredQueryTest {
    @Test fun onlyTheFiltersWithAValueEnterTheTextAndTheArguments() {
        val (sql, args) = FilteredQuery("select * from t where company_id=?", "c")
            .and("a=?", null)
            .and("b=?", 2)
            .andAll("(x,y)<(?,?)", null)
            .andAll("(c or d=?)", listOf("x", "y"))
            .page("x desc,y desc", 101)
        assertEquals("select * from t where company_id=? and b=? and (c or d=?) order by x desc,y desc limit ?", sql)
        assertEquals(listOf<Any>("c", 2, "x", "y", 101), args.toList())
        val (bare, none) = FilteredQuery("select 1").page("id", 1)
        assertEquals("select 1 order by id limit ?" to listOf<Any>(1), bare to none.toList())
    }

    /** O banco compara sem caixa e sem acento ("sao jorge" acha "São Jorge"); `%`, `_` e `\` digitados são texto. */
    @Test fun aSearchFindsTheTextAnywhereAndReadsWildcardsLiterally() {
        val (sql, args) = FilteredQuery("select 1 where true").containing("name", "50% a_b c\\d").containing("login", null).page("id", 1)
        assertEquals("select 1 where true and name collate utf8mb4_unicode_ci like ? order by id limit ?", sql)
        assertEquals(listOf<Any>("%50\\% a\\_b c\\\\d%", 1), args.toList())
    }
}

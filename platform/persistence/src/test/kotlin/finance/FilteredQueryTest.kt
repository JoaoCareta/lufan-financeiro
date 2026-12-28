package finance

import finance.shared.adapters.persistence.FilteredQuery
import finance.shared.adapters.persistence.nameCursor
import finance.shared.kernel.DomainError
import finance.shared.kernel.Page
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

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

    /** Os totais são de tudo o que o filtro acha: a mesma consulta, sem ordem nem limite. */
    @Test fun theWholeQueryHasTheSameFiltersAndNoLimit() {
        val (sql, args) = FilteredQuery("select count(*) from t where company_id=?", "c").and("a=?", 1).and("b=?", null).whole()
        assertEquals("select count(*) from t where company_id=? and a=?" to listOf<Any>("c", 1), sql to args.toList())
    }

    /** O banco compara sem caixa e sem acento ("sao jorge" acha "São Jorge"); `%`, `_` e `\` digitados são texto. */
    @Test fun aSearchFindsTheTextAnywhereAndReadsWildcardsLiterally() {
        val (sql, args) = FilteredQuery("select 1 where true").containing("name", "50% a_b c\\d").containing("login", null).page("id", 1)
        assertEquals("select 1 where true and name collate utf8mb4_unicode_ci like ? order by id limit ?", sql)
        assertEquals(listOf<Any>("%50\\% a\\_b c\\\\d%", 1), args.toList())
    }

    /** A busca única da tela acha pelo nome ou pelo documento; sem texto nenhum, não há filtro. */
    @Test fun aSearchInSeveralColumnsTakesTheOnesWithText() {
        fun search(name: String?, code: String?) =
            FilteredQuery("select 1 where true").containingAny("name" to name, "code" to code).page("id", 1)
        val (both, args) = search("a_b", "12")
        assertEquals(
            "select 1 where true and (name collate utf8mb4_unicode_ci like ? or code collate utf8mb4_unicode_ci like ?) order by id limit ?",
            both,
        )
        assertEquals(listOf<Any>("%a\\_b%", "%12%", 1), args.toList())
        assertEquals("select 1 where true and (name collate utf8mb4_unicode_ci like ?) order by id limit ?", search("a", null).first)
        assertEquals("select 1 where true order by id limit ?", search(null, null).first)
    }

    /** A página seguinte começa depois do nome e do id da última linha, e o nome pode conter o separador do cursor. */
    @Test fun anAlphabeticalPageContinuesAfterTheLastName() {
        val order = " order by name collate utf8mb4_unicode_ci,id limit ?"
        fun page(cursor: String?) = FilteredQuery("select 1 where true").pageByName("name", "id", cursor)
        val (first, none) = page(null)
        assertEquals("select 1 where true$order" to listOf<Any>(Page.SIZE + 1), first to none.toList())
        val id = UUID(0, 7)
        val (next, after) = page(nameCursor("Ana ~ Ção", id).joinToString("~"))
        assertEquals("select 1 where true and (name collate utf8mb4_unicode_ci,id)>(?,?)$order", next)
        assertEquals(listOf<Any>("Ana ~ Ção", id, Page.SIZE + 1), after.toList())
        for (bad in listOf("x", "*~$id", "QQ~x")) {
            assertEquals("Página inválida", assertThrows<DomainError.Invalid> { page(bad) }.message, bad)
        }
    }
}

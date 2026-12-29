package finance

import finance.titles.domain.DuePeriod
import finance.titles.domain.TitleFilter
import finance.titles.domain.TitleStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** O que a lista de títulos aceita como filtro. */
@Tag("unit")
class TitleFilterTest {
    private val always = DuePeriod.of(null, null)

    private fun filter(search: String? = null, status: String? = null, overdue: Boolean? = null) =
        TitleFilter.of(search, status, overdue, always, party, account, due)

    private fun bounds(from: LocalDate?, until: LocalDate?) = DuePeriod.of(from, until).let { it.from to it.until }

    @Test fun theFilterKeepsWhatWasAsked() {
        val read = filter(" aluguel ", "settled")
        assertEquals(listOf("aluguel", TitleStatus.SETTLED, always, party, account), read.run { listOf(text, status, due, party, account) })
        assertEquals(null to null, filter(" ").let { it.text to it.status })
        assertEquals("Situação desconhecida", refusal { filter(status = "late") })
        assertEquals("Busque com até 100 caracteres", refusal { filter("a".repeat(101)) })
    }

    /** O vencido venceu antes de hoje; o falso não filtra. */
    @Test fun overdueIsBeforeToday() {
        assertEquals(due, filter(overdue = true).dueBefore)
        assertNull(filter(overdue = false).dueBefore)
        assertNull(filter().dueBefore)
    }

    @Test fun thePeriodIsInOrderAndInTheCentury() {
        for (good in listOf(due to due, due to null, null to due, null to null)) assertEquals(good, bounds(good.first, good.second))
        assertEquals("A data inicial não pode ser posterior à data final", refusal { bounds(due.plusDays(1), due) })
        val late = LocalDate.of(2101, 1, 1)
        for (bad in listOf(late to null, null to late)) {
            assertEquals("Informe um vencimento entre 2000 e 2100", refusal { bounds(bad.first, bad.second) }, "$bad")
        }
    }
}

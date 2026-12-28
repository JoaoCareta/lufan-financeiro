package finance

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.Money
import finance.titles.api.TitleKind
import finance.titles.domain.Installment
import finance.titles.domain.InstallmentPlan
import finance.titles.domain.Title
import finance.titles.domain.TitleEdit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

/** O lançamento em parcelas: os valores, os vencimentos e o reenvio do mesmo pedido. */
@Tag("unit")
class InstallmentPlanTest {
    private fun issue(installments: Int, amount: String = "100") =
        InstallmentPlan.issue(plan, TitleKind.PAYABLE, details(amount = amount), installments)

    /** O título com outro saldo, como a liquidação o deixa. */
    private fun Title.with(balance: Money) =
        Title.stored(id, kind, Installment(plan, installment, installments), details, balance, cancellation, revision)

    @Test fun oneHundredInThree() {
        val issued = issue(3)
        assertEquals(
            listOf(
                Triple(1, LocalDate.of(2027, 1, 31), money("33.33")),
                Triple(2, LocalDate.of(2027, 2, 28), money("33.33")),
                Triple(3, LocalDate.of(2027, 3, 31), money("33.34")),
            ),
            issued.map { Triple(it.installment, it.details.dueDate, it.details.amount) },
        )
        assertEquals(setOf(listOf(plan, TitleKind.PAYABLE, 3, january)), issued.map { it.origin() }.toSet())
        assertEquals(issued.map { it.details.amount }, issued.map { it.balance })
        assertEquals(listOf(3, setOf(1), setOf(null)), listOf(issued.map { it.id }.toSet().size) + issued.marks())
    }

    private fun Title.origin() = listOf(plan, kind, installments, details.competence)

    private fun List<Title>.marks() = listOf(map { it.revision }.toSet(), map { it.cancellation }.toSet())

    @Test fun aPlanHasFromOneToSixtyInstallments() {
        for (bad in listOf(0, 61)) assertEquals("Informe de 1 a 60 parcelas", refusal { issue(bad) }, "$bad")
        assertEquals(listOf(1, 60), listOf(1, 60).map { issue(it).size })
        assertEquals("O valor não alcança um centavo por parcela", refusal { issue(60, "0.59") })
    }

    @Test fun aReplayRebuildsTheSamePlan() {
        val issued = issue(3)
        fun replays(titles: List<Title> = issued, kind: TitleKind = TitleKind.PAYABLE, installments: Int = 3) =
            InstallmentPlan.replays(titles, kind, details(), installments)
        assertTrue(replays())
        assertTrue(replays(listOf(issued.first().with(Money.ZERO)) + issued.drop(1)))
        assertFalse(replays(kind = TitleKind.RECEIVABLE))
        assertFalse(replays(installments = 2))
        val changed = listOf(
            details(party = PartyId(UUID(9, 9))),
            details(party = null),
            details(account = ChartAccountId(UUID(9, 9))),
            details(text = text(description = "Condomínio")),
            details(text = text(document = "NF 11")),
            details(text = text(note = "Sala 2")),
            details(competence = january.plusMonths(1)),
            details(dueDate = LocalDate.of(2027, 1, 30)),
            details(amount = "100.01"),
        )
        for (other in changed) assertFalse(InstallmentPlan.replays(issued, TitleKind.PAYABLE, other, 3), "$other")
        val last = issued.last()
        assertFalse(replays(issued.dropLast(1) + last.change(TitleEdit(last.details, 1))))
    }
}

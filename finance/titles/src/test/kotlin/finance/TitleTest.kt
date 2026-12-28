package finance

import finance.shared.kernel.Money
import finance.titles.api.TitleKind
import finance.titles.domain.TitleEdit
import finance.titles.domain.TitleStatus
import finance.titles.domain.titleAmount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

private const val STALE = "Este cadastro mudou; recarregue antes de salvar"
private const val GONE = "Este título foi cancelado"

/** O título: o que ele diz, a situação dele, a edição e o cancelamento. */
@Tag("unit")
class TitleTest {
    private val long = "a".repeat(501)

    @Test fun theTextsAreCleanedAndLimited() {
        assertEquals(text("Aluguel", "NF 10", null), text(" Aluguel ", " NF 10 ", " "))
        assertEquals(text("Aluguel", null, "Sala 2"), text("Aluguel", "", " Sala 2"))
        for (bad in listOf(" ", long.take(161))) {
            assertEquals("Informe uma descrição de até 160 caracteres", refusal { text(description = bad) }, bad)
        }
        assertEquals("Informe um documento de até 60 caracteres", refusal { text(document = long.take(61)) })
        assertEquals("Informe uma observação de até 500 caracteres", refusal { text(note = long) })
        val longest = text(long.take(160), long.take(60), long.take(500))
        assertEquals(listOf(160, 60, 500), listOf(longest.description, longest.document, longest.note).map { it?.length })
    }

    @Test fun theDetailsKeepWhatTheTextSays() {
        val details = details(text = text("Aluguel", "NF 10", "Sala 2"))
        assertEquals(listOf("Aluguel", "NF 10", "Sala 2"), listOf(details.description, details.document, details.note))
    }

    @Test fun theAmountIsPositiveAndHasTwoDecimals() {
        val refused = "Informe um valor maior que zero, com até duas casas decimais"
        for (bad in listOf("", "abc", "1.234", "1,20", "-1", "100000000000.01")) assertEquals(refused, refusal { titleAmount(bad) }, bad)
        assertEquals(money("100000000000"), titleAmount("100000000000"))
        assertEquals(money("0.01"), details(amount = "0.01").amount)
        for (bad in listOf("0", "-1")) assertEquals(refused, refusal { details(amount = bad) }, bad)
    }

    @Test fun theCompetenceAndTheDueDateStayInTheCentury() {
        val refused = "Informe uma competência entre 2000 e 2100"
        for (bad in listOf(YearMonth.of(1999, 12), YearMonth.of(2101, 1))) {
            assertEquals(refused, refusal { details(competence = bad) }, "$bad")
        }
        for (good in listOf(YearMonth.of(2000, 1), YearMonth.of(2100, 12))) assertEquals(good, details(competence = good).competence)
        val late = LocalDate.of(2101, 1, 1)
        assertEquals("Informe um vencimento entre 2000 e 2100", refusal { details(dueDate = late) })
    }

    /** A chave é o texto do banco e do contrato, e também o que o JSON escreve. */
    @Test fun everyKeyIsTheTextOfItsEntry() {
        for (entry in TitleKind.entries + TitleStatus.entries) assertEquals(entry.key, entry.toString())
    }

    @Test fun theStatusComesFromTheBalanceAndTheCancellation() {
        assertEquals(TitleStatus.OPEN, title().status)
        assertEquals(TitleStatus.OPEN, title(balance = money("0.01")).status)
        assertEquals(TitleStatus.SETTLED, title(balance = Money.ZERO).status)
        assertEquals(TitleStatus.CANCELLED, title(cancellation = "Lançado em dobro").status)
        assertEquals(listOf("open", "settled", "cancelled"), TitleStatus.entries.map { it.toString() })
    }

    @Test fun dueTodayIsNotOverdueAndYesterdayIs() {
        assertFalse(title().isOverdue(due))
        assertFalse(title().isOverdue(due.minusDays(1)))
        assertTrue(title().isOverdue(due.plusDays(1)))
        assertFalse(title(balance = Money.ZERO).isOverdue(due.plusDays(1)))
        assertFalse(title(cancellation = "Lançado em dobro").isOverdue(due.plusDays(1)))
    }

    @Test fun anEditChangesTheDetailsAndCountsTheRevision() {
        val asked = details(text = text("Condomínio"), amount = "80")
        val edited = title().change(TitleEdit(asked, 1))
        assertEquals(listOf(asked, money("80"), 2), listOf(edited.details, edited.balance, edited.revision))
        assertEquals(listOf(title().id, title().plan, title().kind), listOf(edited.id, edited.plan, edited.kind))
        assertEquals(STALE, conflict { edited.change(TitleEdit(asked, 1)) })
        assertEquals(GONE, conflict { title(cancellation = "Lançado em dobro").change(TitleEdit(asked, 1)) })
    }

    /** Com liquidação de pé, o resto se edita e o saldo fica como estava. */
    @Test fun theAmountIsKeptWhileASettlementStands() {
        val settled = title(balance = money("60"))
        assertEquals("Estorne as liquidações antes de mudar o valor", conflict { settled.change(TitleEdit(details(amount = "120"), 1)) })
        val renamed = settled.change(TitleEdit(details(text = text("Condomínio")), 1))
        assertEquals("Condomínio" to money("60"), renamed.details.description to renamed.balance)
    }

    @Test fun aCancellationNeedsAReasonAndNoSettlement() {
        val cancelled = title().cancel(" Lançado em dobro ", 1)
        assertEquals(listOf("Lançado em dobro", 2, money("100")), listOf(cancelled.cancellation, cancelled.revision, cancelled.balance))
        for (bad in listOf(" ", long)) {
            assertEquals("Informe o motivo com até 500 caracteres", refusal { title().cancel(bad, 1) }, bad)
        }
        assertEquals(500, title().cancel(long.take(500), 1).cancellation?.length)
        for (balance in listOf("60", "0")) {
            assertEquals(
                "Estorne as liquidações antes de cancelar",
                conflict {
                    title(balance = money(balance)).cancel("Erro", 1)
                },
                balance,
            )
        }
        assertEquals(STALE, conflict { title(revision = 2).cancel("Erro", 1) })
        assertEquals(GONE, conflict { cancelled.cancel("Outro motivo", 2) })
    }

    @Test fun aRepeatedCancellationHasTheSameReason() {
        val cancelled = title(cancellation = "Lançado em dobro")
        assertTrue(cancelled.wasCancelledFor(" Lançado em dobro "))
        assertFalse(cancelled.wasCancelledFor("Outro motivo"))
        assertFalse(title().wasCancelledFor("Lançado em dobro"))
    }

    /** O cancelamento também conta uma revisão: sem olhar para ele, a edição que ele venceu pareceria gravada. */
    @Test fun aRepeatedEditIsTheOneThatWasSaved() {
        assertTrue(title().replays(TitleEdit(details(), 1)))
        assertFalse(title().replays(TitleEdit(details(amount = "80"), 1)))
        assertFalse(title(cancellation = "Lançado em dobro").replays(TitleEdit(details(), 1)))
    }
}

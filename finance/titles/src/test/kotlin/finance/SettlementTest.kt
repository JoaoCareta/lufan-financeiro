package finance

import finance.shared.kernel.Money
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.PaymentMethod
import finance.titles.domain.Settlement
import finance.titles.domain.SettlementAmounts
import finance.titles.domain.SettlementDraft
import finance.titles.domain.SettlementReversal
import finance.titles.domain.TitleStatus
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

private const val NO_EXTRA = "Informe juros, multa e desconto com até duas casas decimais"
private const val TOO_MUCH_OFF = "O desconto precisa ser menor que a soma do principal, dos juros e da multa"
private const val NO_DATE = "Informe uma data entre 01/01/2000 e hoje"

/** A liquidação: o que ela diz, quanto baixa do título, quanto passa pelo caixa, o reenvio e o estorno. */
@Tag("unit")
class SettlementTest {
    private val today = LocalDate.of(2027, 2, 10)
    private val day = LocalDate.of(2027, 2, 1)
    private val bank = FinancialAccountId(UUID(0, 4))

    private fun amounts(principal: String = "40", interest: String = "0", fine: String = "0", discount: String = "0") =
        SettlementAmounts.of(principal, interest, fine, discount)

    private fun draft(
        amounts: SettlementAmounts = amounts(),
        date: LocalDate = day,
        account: FinancialAccountId = bank,
        method: String = "pix",
    ) = SettlementDraft.of(date, amounts, account, method, today)

    private fun settlement(draft: SettlementDraft = draft(), reversal: SettlementReversal? = null) =
        Settlement(MovementId(UUID(0, 5)), title().id, draft, reversal)

    /** 100,00: liquida 40,00, liquida o resto com juros, multa e desconto, e estorna a segunda. */
    @Test fun theWholeCycle() {
        val partly = title().settle(draft())
        assertEquals(TitleStatus.OPEN to money("60"), partly.status to partly.balance)
        val rest = draft(amounts("60", interest = "2", fine = "1", discount = "3"))
        assertEquals(money("60"), rest.amounts.cash)
        val settled = partly.settle(rest)
        assertEquals(TitleStatus.SETTLED to Money.ZERO, settled.status to settled.balance)
        val reopened = settled.restore(rest.amounts.principal)
        assertEquals(TitleStatus.OPEN to money("60"), reopened.status to reopened.balance)
        assertEquals(listOf(1, 1, 1), listOf(partly, settled, reopened).map { it.revision })
        assertEquals(title().details, reopened.details)
    }

    @Test fun thePrincipalIsPositiveAndUpToTheBalance() {
        val owed = title(balance = money("40"))
        for (bad in listOf("0", "40.01")) {
            assertEquals("Informe o principal de até R$ 40,00", refusal { owed.settle(draft(amounts(bad))) }, bad)
        }
        for (good in listOf("0.01", "40")) assertEquals(money("40") - money(good), owed.settle(draft(amounts(good))).balance)
        for (bad in listOf("", "abc", "1,00", "-1", "1.234", "100000000000.01")) {
            assertEquals("Informe o principal de até R$ 100.000.000.000,00", refusal { amounts(bad) }, bad)
        }
        assertEquals(money("100000000000"), amounts("100000000000").principal)
    }

    @Test fun interestFineAndDiscountGoFromZeroToTheCap() {
        for (bad in listOf("", "abc", "1,00", "-1", "1.234", "100000000000.01")) {
            assertEquals(NO_EXTRA, refusal { amounts(interest = bad) }, bad)
            assertEquals(NO_EXTRA, refusal { amounts(fine = bad) }, bad)
            assertEquals(NO_EXTRA, refusal { amounts(discount = bad) }, bad)
        }
        val cap = "100000000000"
        val largest = amounts(cap, cap, cap, cap)
        assertEquals(List(4) { money(cap) }, listOf(largest.principal, largest.interest, largest.fine, largest.discount))
        assertEquals(money("200000000000"), largest.cash)
    }

    @Test fun theDiscountIsSmallerThanTheSum() {
        for (bad in listOf("43", "43.01")) assertEquals(TOO_MUCH_OFF, refusal { amounts("40", "2", "1", bad) }, bad)
        assertEquals(money("0.01"), amounts("40", "2", "1", "42.99").cash)
        assertEquals(TOO_MUCH_OFF, refusal { amounts("0", discount = "1") })
        // Sem desconto não há o que recusar aqui: o principal zerado quem recusa é o título, que sabe o saldo.
        assertEquals(Money.ZERO, amounts("0").cash)
    }

    @Test fun theDayIsPastAndTheMethodIsKnown() {
        for (bad in listOf(LocalDate.of(1999, 12, 31), today.plusDays(1))) assertEquals(NO_DATE, refusal { draft(date = bad) }, "$bad")
        for (good in listOf(LocalDate.of(2000, 1, 1), today)) assertEquals(good, draft(date = good).date)
        for (bad in listOf("", "cheque", "PIX")) assertEquals("Meio de pagamento desconhecido", refusal { draft(method = bad) }, bad)
        for (method in PaymentMethod.entries) assertEquals(method, draft(method = method.key).method)
    }

    /** A chave é o texto do banco e do contrato, e também o que o JSON escreve. */
    @Test fun everyMethodIsTheTextOfItsEntry() {
        assertEquals(listOf("cash", "pix", "card", "boleto", "transfer"), PaymentMethod.entries.map { it.toString() })
    }

    @Test fun aCancelledTitleIsNotSettled() {
        val cancelled = title(cancellation = "Lançado em dobro")
        assertEquals("Este título foi cancelado", conflict { cancelled.settle(draft()) })
        assertEquals("Este título foi cancelado", conflict { cancelled.settle(draft(amounts("0"))) })
    }

    /** O que se paga sai do caixa, e o que se recebe entra. */
    @Test fun theCashFollowsTheKind() {
        assertEquals(Flow.OUTFLOW, title(kind = TitleKind.PAYABLE).flow)
        assertEquals(Flow.INFLOW, title(kind = TitleKind.RECEIVABLE).flow)
    }

    @Test fun aReplayComparesEveryField() {
        val said = amounts("40", "2", "1", "3")
        val made = settlement(draft(said))
        assertTrue(made.replays(title().id, draft(amounts("40.00", "2.0", "1", "3"))))
        assertFalse(made.replays(TitleId(UUID(1, 2)), draft(said)))
        val others = mapOf(
            "data" to draft(said, date = day.plusDays(1)),
            "principal" to draft(amounts("41", "2", "1", "3")),
            "juros" to draft(amounts("40", "1", "1", "3")),
            "multa" to draft(amounts("40", "2", "2", "3")),
            "desconto" to draft(amounts("40", "2", "1", "2")),
            "conta" to draft(said, account = FinancialAccountId(UUID(0, 9))),
            "meio" to draft(said, method = "cash"),
        )
        for ((field, asked) in others) assertFalse(made.replays(title().id, asked), field)
    }

    /** A estornada também confirma o pedido que a fez: ele foi gravado, e o estorno veio depois. */
    @Test fun aReversedSettlementStillConfirmsItsRequest() {
        assertTrue(settlement(reversal = SettlementReversal(day, "Conta errada")).replays(title().id, draft()))
    }

    @Test fun aReversalNeedsAReasonAndADayFromTheSettlementOn() {
        assertEquals(SettlementReversal(day, "Conta errada"), settlement().reverse(day, " Conta errada ", today))
        assertEquals(today, settlement().reverse(today, "Conta errada", today).date)
        assertEquals("O estorno não pode ser anterior à liquidação", refusal { settlement().reverse(day.minusDays(1), "Erro", today) })
        assertEquals(NO_DATE, refusal { settlement().reverse(today.plusDays(1), "Erro", today) })
        for (bad in listOf(" ", "a".repeat(501))) {
            assertEquals("Informe o motivo com até 500 caracteres", refusal { settlement().reverse(day, bad, today) }, bad)
        }
        assertEquals(500, settlement().reverse(day, "a".repeat(500), today).reason.length)
    }

    @Test fun aSettlementIsReversedOnce() {
        val reversed = settlement(reversal = SettlementReversal(day, "Conta errada"))
        assertEquals("Esta liquidação já foi estornada", conflict { reversed.reverse(day, "Conta errada", today) })
        assertEquals("Esta liquidação já foi estornada", conflict { reversed.reverse(day.minusDays(1), " ", today) })
    }

    @Test fun aRepeatedReversalHasTheSameSettlementDayAndReason() {
        val reversed = settlement(reversal = SettlementReversal(day, "Conta errada"))
        assertTrue(reversed.wasReversed(reversed.id, day, " Conta errada "))
        assertFalse(reversed.wasReversed(MovementId(UUID(0, 6)), day, "Conta errada"))
        assertFalse(reversed.wasReversed(reversed.id, today, "Conta errada"))
        assertFalse(reversed.wasReversed(reversed.id, day, "Erro"))
        assertFalse(settlement().wasReversed(settlement().id, day, "Conta errada"))
    }
}

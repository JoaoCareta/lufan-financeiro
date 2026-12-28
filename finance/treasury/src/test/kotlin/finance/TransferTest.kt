package finance

import finance.shared.kernel.DomainError
import finance.shared.kernel.Money
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountName
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Opening
import finance.treasury.domain.Transfer
import finance.treasury.domain.TransferDraft
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.util.UUID

private const val DATE = "Informe uma data entre 01/01/2000 e hoje"

/** A transferência entre duas contas da empresa: um registro e dois lançamentos, e o estorno que os desfaz. */
@Tag("unit")
class TransferTest {
    private val today = LocalDate.of(2027, 3, 15)
    private val day = LocalDate.of(2027, 2, 1)
    private val bank = account(1, "Banco", LocalDate.of(2027, 1, 10))
    private val cash = account(2, "Caixa", LocalDate.of(2027, 1, 20))
    private val id = UUID(0, 10)
    private val draft = draft()
    private val transfer = Transfer.register(id, draft, bank, cash, today)

    private fun account(number: Long, name: String, opened: LocalDate, active: Boolean = true) = FinancialAccount.stored(
        FinancialAccountId(UUID(0, number)),
        AccountDetails(AccountName.of(name), null),
        Opening.of(opened, "0", overdrawn = false, today),
        active,
        1,
    )

    private fun draft(
        from: FinancialAccount = bank,
        to: FinancialAccount = cash,
        date: LocalDate = day,
        amount: String = "120",
        description: String = "Reforço",
    ) = TransferDraft.of(from.id, to.id, date, money(amount), description)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun movement(number: Long) = MovementId(UUID(0, number))

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun aTransferLeavesOneAccountAndEntersTheOther() {
        assertEquals(listOf(id, draft, null), listOf(transfer.id, transfer.draft, transfer.reverses))
        val movements = transfer.movements(movement(21), movement(22))
        assertEquals(
            listOf(
                listOf(movement(21), bank.id, day, Flow.OUTFLOW, money("120"), "Reforço", id, null),
                listOf(movement(22), cash.id, day, Flow.INFLOW, money("120"), "Reforço", id, null),
            ),
            movements.map { listOf(it.id, it.account, it.date, it.flow, it.amount, it.description, it.transfer, it.reverses) },
        )
    }

    @Test fun aTransferNeedsTwoAccountsAnAmountAndADescription() {
        assertEquals("Escolha duas contas diferentes", refusal { draft(to = bank) })
        for (bad in listOf("0", "-1")) {
            assertEquals("Informe um valor maior que zero, com até duas casas decimais", refusal { draft(amount = bad) }, bad)
        }
        for (bad in listOf("", " ", "a".repeat(161))) {
            assertEquals("Informe uma descrição de até 160 caracteres", refusal { draft(description = bad) }, bad)
        }
        assertEquals("a".repeat(160), draft(description = " " + "a".repeat(160)).description)
    }

    @Test fun bothAccountsAcceptTheDate() {
        fun register(date: LocalDate, from: FinancialAccount = bank, to: FinancialAccount = cash) =
            Transfer.register(id, draft(from, to, date), from, to, today)
        assertEquals(today, register(today).draft.date)
        assertEquals(DATE, refusal { register(today.plusDays(1)) })
        val early = LocalDate.of(2027, 1, 19)
        assertEquals("A data é anterior ao saldo inicial da conta Caixa", refusal { register(early) })
        assertEquals("A data é anterior ao saldo inicial da conta Caixa", refusal { register(early, cash, bank) })
        val closed = account(3, "Antiga", LocalDate.of(2027, 1, 1), active = false)
        assertEquals("A conta Antiga está inativa", refusal { register(day, closed, bank) })
        assertEquals("A conta Antiga está inativa", refusal { register(day, bank, closed) })
    }

    @Test fun theReversalSwapsTheAccounts() {
        val reversal = transfer.reverse(UUID(0, 11), today, today, reversed = false)
        assertEquals(UUID(0, 11) to id, reversal.id to reversal.reverses)
        assertEquals(draft(cash, bank, today), reversal.draft)
        val movements = transfer.movements(movement(21), movement(22))
        val ids = listOf(movement(31), movement(32)).iterator()
        val undone = reversal.undo(movements, ids::next)
        assertEquals(
            listOf(
                listOf(movement(31), bank.id, today, Flow.INFLOW, money("120"), "Reforço", reversal.id, movement(21)),
                listOf(movement(32), cash.id, today, Flow.OUTFLOW, money("120"), "Reforço", reversal.id, movement(22)),
            ),
            undone.map { listOf(it.id, it.account, it.date, it.flow, it.amount, it.description, it.transfer, it.reverses) },
        )
    }

    /** Desfeito um lado só, o dinheiro sairia de uma conta sem voltar à outra. */
    @Test fun oneSideOfATransferIsNotReversedAlone() {
        for (side in transfer.movements(movement(21), movement(22))) {
            assertEquals(
                "Este movimento é de uma transferência: estorne a transferência inteira",
                conflict { side.reverse(movement(31), today, today, reversed = false) },
            )
        }
    }

    @Test fun aTransferIsReversedOnceBetweenItsDateAndToday() {
        assertEquals(day, transfer.reverse(UUID(0, 11), day, today, reversed = false).draft.date)
        assertEquals("Esta transferência já foi estornada", conflict { transfer.reverse(UUID(0, 11), today, today, reversed = true) })
        assertEquals(
            "O estorno não pode ser anterior ao movimento",
            refusal { transfer.reverse(UUID(0, 11), day.minusDays(1), today, reversed = false) },
        )
        assertEquals(DATE, refusal { transfer.reverse(UUID(0, 11), today.plusDays(1), today, reversed = false) })
        val reversal = transfer.reverse(UUID(0, 11), today, today, reversed = false)
        assertEquals("Um estorno não pode ser estornado", conflict { reversal.reverse(UUID(0, 12), today, today, reversed = false) })
    }

    @Test fun aReplayComparesEveryField() {
        assertTrue(transfer.replays(draft))
        val other = account(3, "Outra", day)
        val others = listOf(
            draft(from = other),
            draft(to = other),
            draft(date = today),
            draft(amount = "120.01"),
            draft(description = "Outro"),
        )
        for (changed in others) assertFalse(transfer.replays(changed))
        val reversal = transfer.reverse(UUID(0, 11), today, today, reversed = false)
        assertFalse(reversal.replays(reversal.draft))
        assertTrue(reversal.replays(transfer, today))
        assertFalse(reversal.replays(transfer, day))
        assertFalse(transfer.replays(transfer, day))
        assertFalse(reversal.replays(Transfer.register(UUID(0, 12), draft, bank, cash, today), today))
    }
}

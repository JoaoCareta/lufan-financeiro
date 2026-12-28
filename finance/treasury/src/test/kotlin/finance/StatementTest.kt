package finance

import finance.shared.kernel.DomainError
import finance.shared.kernel.Money
import finance.treasury.api.CashEntry
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountName
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Movement
import finance.treasury.domain.Opening
import finance.treasury.domain.Position
import finance.treasury.domain.StatementPeriod
import finance.treasury.domain.entryAmount
import finance.treasury.domain.runningBalance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.util.UUID

private const val AMOUNT = "Informe um valor maior que zero, com até duas casas decimais"
private const val DESCRIPTION = "Informe uma descrição de até 160 caracteres"
private const val DATE = "Informe uma data entre 01/01/2000 e hoje"

/** O lançamento do caixa, o estorno dele e o extrato que os soma. */
@Tag("unit")
class StatementTest {
    private val today = LocalDate.of(2027, 3, 15)
    private val opening = Opening.of(LocalDate.of(2027, 1, 10), "100.00", overdrawn = false, today)
    private val account = account(active = true)

    private fun account(active: Boolean) = FinancialAccount.stored(
        FinancialAccountId(UUID(0, 1)),
        AccountDetails(AccountName.of("Caixa"), null),
        opening,
        active,
        1,
    )

    private fun january(day: Int) = LocalDate.of(2027, 1, day)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun id(number: Long) = MovementId(UUID(0, number))

    private fun entry(number: Long, date: LocalDate, flow: Flow, amount: String, description: String = "Venda") =
        CashEntry(id(number), account.id, date, flow, money(amount), description)

    private fun record(entry: CashEntry, account: FinancialAccount = this.account) = Movement.record(entry, account, today)

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    private fun state(movement: Movement) = listOf(
        movement.id,
        movement.account,
        movement.date,
        movement.flow,
        movement.amount,
        movement.description,
        movement.transfer,
        movement.reverses,
    )

    private fun period(from: LocalDate?, until: LocalDate?) = StatementPeriod.of(from, until, today, opening).let { it.from to it.until }

    @Test fun theBalanceOfEachDay() {
        val sale = record(entry(1, january(11), Flow.INFLOW, "50"))
        val bill = record(entry(2, january(12), Flow.OUTFLOW, "30.50", "Conta"))
        val reversal = bill.reverse(id(3), january(15), today, reversed = false)
        assertEquals(listOf("50.00", "-30.50", "30.50").map(::money), listOf(sale, bill, reversal).map { it.signed })
        assertEquals(listOf("150", "119.50", "150").map(::money), runningBalance(opening.amount, listOf(sale, bill, reversal)))
        assertEquals(emptyList<Money>(), runningBalance(opening.amount, emptyList()))
    }

    @Test fun theStatementStartsAtTheOpening() {
        assertEquals(january(10) to january(31), period(january(1), january(31)))
        assertEquals(january(10) to january(10), period(january(1), january(10)))
        assertEquals(january(11) to january(11), period(january(11), january(11)))
        assertEquals("O período é anterior ao saldo inicial da conta", refusal { period(january(1), january(9)) })
    }

    @Test fun withoutDatesItIsTheCurrentMonth() {
        assertEquals(LocalDate.of(2027, 3, 1) to today, period(null, null))
        assertEquals(january(20) to today, period(january(20), null))
        assertEquals(LocalDate.of(2027, 2, 1) to LocalDate.of(2027, 2, 28), period(null, LocalDate.of(2027, 2, 28)))
    }

    @Test fun aStatementCoversUpToOneYear() {
        val lastYear = LocalDate.of(2027, 12, 31)
        assertEquals(january(10) to lastYear, period(LocalDate.of(2026, 12, 31), lastYear))
        assertEquals("O período máximo é de 1 ano", refusal { period(LocalDate.of(2026, 12, 30), lastYear) })
        assertEquals("A data inicial não pode ser posterior à data final", refusal { period(january(12), january(11)) })
        assertEquals("Informe um período entre 2000 e 2100", refusal { period(LocalDate.of(2100, 12, 1), LocalDate.of(2101, 1, 1)) })
    }

    @Test fun aPositionPointsAtTheEntriesAlreadyCounted() {
        val period = StatementPeriod.of(january(11), january(12), today, opening)
        assertEquals(Position(january(11), 0), period.start)
        assertEquals(Position(january(12), Long.MAX_VALUE), period.end)
        assertNull(Position.of(null))
        val inside = listOf(Position(january(11), 3), Position(january(12), 9))
        assertEquals(listOf(period.start) + inside, listOf(null, "2027-01-11~3", "2027-01-12~9").map(period::after))
        for (outside in listOf("2027-01-10~3", "2027-01-13~3")) {
            assertEquals("Página inválida", refusal { period.after(outside) }, outside)
        }
        assertEquals(Position(january(12), 7), Position.of("2027-01-12~7"))
        for (bad in listOf("", "x~1", "2027-01-12", "2027-01-12~x", "2027-01-12~1~2")) {
            assertEquals("Página inválida", refusal { Position.of(bad) }, bad)
        }
        assertEquals(listOf(january(12), 7L), Position(january(12), 7).key)
        assertEquals(LocalDate.of(2100, 12, 31), Position.LAST.date)
        assertEquals(Long.MAX_VALUE, Position.LAST.entry)
    }

    @Test fun aMovementKeepsWhatWasAsked() {
        val movement = record(entry(1, january(10), Flow.OUTFLOW, "0.01", " Tarifa "))
        assertEquals(listOf(id(1), account.id, january(10), Flow.OUTFLOW, money("0.01"), "Tarifa", null, null), state(movement))
        assertEquals(today, record(entry(1, today, Flow.INFLOW, "1")).date)
        assertEquals(160, record(entry(1, today, Flow.INFLOW, "1", "a".repeat(160))).description.length)
    }

    @Test fun aMovementIsRefusedByItsAmountDateOrAccount() {
        for (bad in listOf("0", "-1")) assertEquals(AMOUNT, refusal { record(entry(1, today, Flow.INFLOW, bad)) }, bad)
        for (bad in listOf("", "a".repeat(161))) assertEquals(DESCRIPTION, refusal { record(entry(1, today, Flow.INFLOW, "1", bad)) })
        for (bad in listOf(today.plusDays(1), LocalDate.of(1999, 12, 31))) {
            assertEquals(DATE, refusal { record(entry(1, bad, Flow.INFLOW, "1")) })
        }
        assertEquals(
            "A data é anterior ao saldo inicial da conta Caixa",
            refusal { record(entry(1, january(9), Flow.INFLOW, "1")) },
        )
        assertEquals("A conta Caixa está inativa", refusal { record(entry(1, today, Flow.INFLOW, "1"), account(active = false)) })
    }

    @Test fun aTypedAmountIsPositiveWithUpToTwoPlaces() {
        assertEquals(money("0.01"), entryAmount("0.01"))
        assertEquals(money("100000000000"), entryAmount("100000000000"))
        for (bad in listOf("0", "0.00", "", "-1", "1.234", "100000000000.01")) assertEquals(AMOUNT, refusal { entryAmount(bad) }, bad)
    }

    /** O banco guarda o valor com sinal; o domínio, o sentido e o valor positivo. */
    @Test fun aStoredMovementReadsItsFlowFromTheSign() {
        fun stored(signed: String) =
            Movement.stored(id(1), account.id, today, money(signed), "Venda", transfer = UUID(0, 5), reverses = id(4))
        assertEquals(listOf(id(1), account.id, today, Flow.OUTFLOW, money("30.50"), "Venda", UUID(0, 5), id(4)), state(stored("-30.50")))
        assertEquals(Flow.INFLOW to money("30.50"), stored("30.50").let { it.flow to it.amount })
        for (signed in listOf("-30.50", "30.50")) assertEquals(money(signed), stored(signed).signed)
    }

    @Test fun aReversalUndoesOneMovementOnce() {
        val sale = record(entry(1, january(12), Flow.INFLOW, "50"))
        val reversal = sale.reverse(id(2), january(12), today, reversed = false)
        assertEquals(listOf(id(2), account.id, january(12), Flow.OUTFLOW, money("50"), "Venda", null, id(1)), state(reversal))
        assertEquals("Este movimento já foi estornado", conflict { sale.reverse(id(3), today, today, reversed = true) })
        assertEquals("Um estorno não pode ser estornado", conflict { reversal.reverse(id(3), today, today, reversed = false) })
        assertEquals(
            "O estorno não pode ser anterior ao movimento",
            refusal { sale.reverse(id(3), january(11), today, reversed = false) },
        )
        assertEquals(DATE, refusal { sale.reverse(id(3), today.plusDays(1), today, reversed = false) })
    }
}

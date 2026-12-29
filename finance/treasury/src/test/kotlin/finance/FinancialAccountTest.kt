package finance

import finance.shared.kernel.DomainError
import finance.shared.kernel.Money
import finance.treasury.api.FinancialAccountId
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountEdit
import finance.treasury.domain.AccountKind
import finance.treasury.domain.AccountName
import finance.treasury.domain.BankDetails
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Opening
import finance.treasury.domain.totalOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.util.UUID

private const val STALE = "Este cadastro mudou; recarregue antes de salvar"
private const val BANK = "Informe o banco com até 80 caracteres"
private const val NUMBERS = "Informe agência e conta com até 20 caracteres"
private const val OPENING = "Informe o saldo inicial com até duas casas decimais"
private const val PAST = "Informe uma data entre 01/01/2000 e hoje"
private const val NOT_EMPTY = "Zere o saldo antes de inativar a conta"

/** A conta financeira: o cadastro, o saldo inicial e o que ela aceita receber. */
@Tag("unit")
class FinancialAccountTest {
    private val today = LocalDate.of(2027, 3, 15)
    private val opened = LocalDate.of(2027, 1, 10)
    private val id = FinancialAccountId(UUID(0, 1))
    private val details = bank("Banco Modelo", "Banco", "0001", "12345-6")
    private val opening = Opening.of(opened, "100.00", overdrawn = false, today)
    private val account = FinancialAccount.stored(id, details, opening, active = true, 1)

    private fun bank(name: String, bank: String? = "Banco", branch: String? = null, number: String? = null) =
        AccountDetails(AccountName.of(name), BankDetails.of(AccountKind.BANK, bank, branch, number))

    private fun cash(name: String) = AccountDetails(AccountName.of(name), null)

    private fun opening(amount: String, date: LocalDate = opened) = Opening.of(date, amount.removePrefix("-"), "-" in amount, today)

    private fun edit(details: AccountDetails = this.details, opening: Opening = this.opening, active: Boolean = true, revision: Int = 1) =
        AccountEdit(details, opening, active, revision)

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    private fun state(account: FinancialAccount) = listOf(account.id, account.details, account.opening, account.active, account.revision)

    @Test fun anAccountIsBornActiveInItsFirstRevision() {
        assertEquals(listOf(id, details, opening, true, 1), state(FinancialAccount.register(id, details, opening)))
    }

    @Test fun aNameIsUniqueInTheCompany() {
        assertEquals("Caixa", AccountName.of(" Caixa\u200B ").text)
        assertEquals(160, AccountName.of("a".repeat(160)).text.length)
        for (bad in listOf("", "  ", "a".repeat(161))) {
            assertEquals("Informe um nome de até 160 caracteres", refusal { AccountName.of(bad) }, bad)
        }
        val taken = "Já existe uma conta com este nome"
        val other = FinancialAccount.stored(FinancialAccountId(UUID(0, 2)), cash("Cofre à parte"), opening, active = false, 1)
        val all = listOf(account, other)
        // O nome da inativa também conta: reativada, ela ficaria repetida.
        for (name in listOf("BANCO MODELO", "cofre a parte")) {
            val rival = FinancialAccount.register(FinancialAccountId(UUID(0, 3)), cash(name), opening)
            assertEquals(taken, conflict { rival.requireOwnName(all) }, name)
        }
        FinancialAccount.register(FinancialAccountId(UUID(0, 3)), cash("Outra"), opening).requireOwnName(all)
        account.change(edit(bank("BANCO MODELO")), money("100"), null).requireOwnName(all)
    }

    @Test fun onlyABankAccountHasBankDetails() {
        val whole = checkNotNull(BankDetails.of(AccountKind.BANK, " Banco ", " 0001 ", " 1-2 "))
        assertEquals(listOf("Banco", "0001", "1-2"), listOf(whole.bank, whole.branch, whole.number))
        val alone = checkNotNull(BankDetails.of(AccountKind.BANK, "b".repeat(80), "", null))
        assertEquals(listOf(80, null, null), listOf(alone.bank.length, alone.branch, alone.number))
        for (bad in listOf(null, "", " ", "b".repeat(81))) {
            assertEquals(BANK, refusal { BankDetails.of(AccountKind.BANK, bad, null, null) }, bad)
        }
        val limit = "1".repeat(20)
        val longest = checkNotNull(BankDetails.of(AccountKind.BANK, "Banco", limit, limit))
        assertEquals(limit to limit, longest.branch to longest.number)
        assertEquals(NUMBERS, refusal { BankDetails.of(AccountKind.BANK, "Banco", limit + "1", null) })
        assertEquals(NUMBERS, refusal { BankDetails.of(AccountKind.BANK, "Banco", null, limit + "1") })
        assertNull(BankDetails.of(AccountKind.CASH, null, "", " "))
        for ((bank, branch, number) in listOf(Triple("Banco", null, null), Triple(null, "1", null), Triple(null, null, "1"))) {
            assertEquals("Dados bancários são só de conta em banco", refusal { BankDetails.of(AccountKind.CASH, bank, branch, number) })
        }
        assertEquals(listOf(AccountKind.BANK, AccountKind.CASH), listOf(details, cash("Caixa")).map { it.kind })
    }

    @Test fun theOpeningMayBeOverdrawn() {
        assertEquals(money("-24.62"), Opening.of(opened, "24.62", overdrawn = true, today).amount)
        assertEquals(money("24.62"), Opening.of(opened, "24.62", overdrawn = false, today).amount)
        assertEquals(OPENING, refusal { Opening.of(opened, "-1", overdrawn = true, today) })
        assertEquals(Money.ZERO, Opening.of(opened, "0", overdrawn = true, today).amount)
        assertEquals("0.00", Opening.of(opened, "0", overdrawn = true, today).amount.toString())
    }

    @Test fun theOpeningHasALimitAndADateUntilToday() {
        assertEquals(money("100000000000"), Opening.of(today, "100000000000.00", overdrawn = false, today).amount)
        for (bad in listOf("", "1.234", "100000000000.01", "mil")) {
            assertEquals(OPENING, refusal { Opening.of(opened, bad, overdrawn = false, today) }, bad)
        }
        for (date in listOf(LocalDate.of(1999, 12, 31), today.plusDays(1))) {
            assertEquals(PAST, refusal { Opening.of(date, "1", overdrawn = false, today) })
        }
        assertEquals(LocalDate.of(2000, 1, 1), Opening.of(LocalDate.of(2000, 1, 1), "1", overdrawn = false, today).date)
    }

    @Test fun theOpeningStaysUntilTheFirstMovement() {
        val first = LocalDate.of(2027, 1, 20)
        val late = "O saldo inicial não pode ser depois do primeiro movimento"
        assertEquals(late, conflict { account.change(edit(opening = opening("100", first.plusDays(1))), money("100"), first) })
        for ((date, firstMovement) in listOf(first to first, today to null)) {
            val moved = opening("-5", date)
            val changed = account.change(edit(opening = moved), money("100"), firstMovement)
            assertEquals(listOf(id, details, moved, true, 2), state(changed))
            assertTrue(changed.openingChanged(account))
        }
        assertFalse(account.change(edit(cash("Caixa")), money("100"), first).openingChanged(account))
        assertTrue(account.change(edit(opening = opening("100", opened.minusDays(1))), money("100"), first).openingChanged(account))
    }

    /** Só a passagem de ativa para inativa é inativação; editar a que já está inativa não é outra. */
    @Test fun onlyAnActiveAccountIsDeactivated() {
        val inactive = FinancialAccount.stored(id, details, opening, active = false, 1)
        assertTrue(account.deactivatedBy(inactive))
        for ((from, to) in listOf(account to account, inactive to inactive, inactive to account)) assertFalse(from.deactivatedBy(to))
    }

    @Test fun onlyAnEmptyAccountIsDeactivated() {
        for (balance in listOf("0.01", "-0.01", "100")) {
            assertEquals(NOT_EMPTY, conflict { account.change(edit(active = false), money(balance), null) }, balance)
        }
        assertFalse(account.change(edit(active = false), Money.ZERO, null).active)
        // O saldo que vale é o de depois da edição, que também muda o inicial.
        assertEquals(NOT_EMPTY, conflict { account.change(edit(opening = opening("90"), active = false), Money.ZERO, null) })
        assertFalse(account.change(edit(opening = opening("30"), active = false), money("70"), null).active)
    }

    /** O estorno pode deixar saldo numa conta inativa: ela ainda se renomeia e se reativa, mas a edição não lhe dá outro saldo. */
    @Test fun anInactiveAccountIsStillEdited() {
        val inactive = FinancialAccount.stored(id, details, opening, active = false, 3)
        val renamed = inactive.change(edit(cash("Antiga"), active = false, revision = 3), money("120"), null)
        assertEquals(listOf(id, cash("Antiga"), opening, false, 4), state(renamed))
        assertTrue(inactive.change(edit(revision = 3), money("120"), null).active)
        val richer = edit(opening = opening("150"), active = false, revision = 3)
        assertEquals(NOT_EMPTY, conflict { inactive.change(richer, money("120"), null) })
        assertFalse(inactive.change(edit(opening = opening("30"), active = false, revision = 3), money("70"), null).active)
    }

    @Test fun anEntryNeedsAnActiveAccountAlreadyOpened() {
        account.requireEntry(opened)
        assertEquals(
            "A data é anterior ao saldo inicial da conta Banco Modelo",
            refusal { account.requireEntry(opened.minusDays(1)) },
        )
        val inactive = FinancialAccount.stored(id, details, opening, active = false, 1)
        assertEquals("A conta Banco Modelo está inativa", refusal { inactive.requireEntry(opened) })
        assertEquals(account, FinancialAccount.chosen(account))
        assertEquals("Escolha uma conta da empresa", refusal { FinancialAccount.chosen(null) })
    }

    @Test fun theBalanceIsTheOpeningAndTheMovements() {
        assertEquals(money("69.50"), account.balance(money("-30.50")))
        assertEquals(money("-20"), account.balance(money("-120")))
        assertEquals(money("49.50"), totalOf(listOf(money("69.50"), money("-20"))))
        assertEquals(Money.ZERO, totalOf(emptyList()))
    }

    @Test fun anEditOfAnotherRevisionIsRefused() {
        for (revision in listOf(0, 2)) assertEquals(STALE, conflict { account.change(edit(revision = revision), Money.ZERO, null) })
    }

    @Test fun aReplayComparesEveryField() {
        assertTrue(account.replays(details, opening))
        val others = listOf(
            bank("Outro", "Banco", "0001", "12345-6"),
            bank("Banco Modelo", "Outro", "0001", "12345-6"),
            bank("Banco Modelo", "Banco", "0002", "12345-6"),
            bank("Banco Modelo", "Banco", "0001", "6"),
            cash("Banco Modelo"),
        )
        val openings = listOf(opening("100.01"), opening("-100"), opening("100", opened.plusDays(1)))
        for (other in others) {
            assertFalse(account.replays(other, opening))
            assertFalse(account.replays(edit(other)))
        }
        for (other in openings) {
            assertFalse(account.replays(details, other))
            assertFalse(account.replays(edit(opening = other)))
        }
        assertFalse(FinancialAccount.stored(id, details, opening, active = true, 2).replays(details, opening))
        assertTrue(account.replays(edit()))
        assertFalse(account.replays(edit(active = false)))
    }
}

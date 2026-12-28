package finance

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.chart.domain.AccountDetails
import finance.chart.domain.AccountEdit
import finance.chart.domain.Chart
import finance.chart.domain.ChartAccount
import finance.chart.domain.ChartCode
import finance.chart.domain.ChartGroup
import finance.chart.domain.ChartName
import finance.chart.domain.GroupEdit
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

private const val STALE = "Este cadastro mudou; recarregue antes de salvar"
private const val SAME_GROUP = "Já existe um grupo com este nome"
private const val SAME_ACCOUNT = "Já existe uma conta com este nome neste grupo"
private const val INACTIVE = "Escolha um grupo ativo"

/** O plano de contas: o que cada grupo e cada conta aceita, olhando os vizinhos. */
@Tag("unit")
class ChartTest {
    private val revenue = group(1, Nature.REVENUE, "Serviços")
    private val fixed = group(2, Nature.EXPENSE, "Despesas fixas")
    private val variable = group(3, Nature.EXPENSE, "Despesas variáveis")
    private val closed = group(4, Nature.EXPENSE, "Encerrado", active = false)
    private val rent = account(11, fixed, "Aluguel", "ALU-1")
    private val old = account(12, closed, "Multas", null)
    private val chart = Chart(listOf(revenue, fixed, variable, closed), listOf(rent, old))

    private fun group(id: Long, nature: Nature, name: String, active: Boolean = true, revision: Int = 1) =
        ChartGroup.stored(UUID(0, id), nature, ChartName.of(name), active, revision)

    private fun account(id: Long, group: ChartGroup, name: String, code: String?, active: Boolean = true, revision: Int = 1) =
        ChartAccount.stored(accountId(id), details(group.id, name, code), active, revision)

    private fun accountId(id: Long) = ChartAccountId(UUID(0, id))

    private fun details(group: UUID, name: String, code: String? = null) =
        AccountDetails(group, ChartCode.optional(code), ChartName.of(name))

    private fun edit(name: String, active: Boolean = true, revision: Int = 1) = GroupEdit(ChartName.of(name), active, revision)

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    private fun state(group: ChartGroup) = listOf(group.id, group.nature, group.name.text, group.active, group.revision)

    private fun state(account: ChartAccount) =
        listOf(account.id.value, account.group, account.code?.text, account.name.text, account.active, account.revision)

    @Test fun aNameHasUpTo160Characters() {
        assertEquals("Vendas", ChartName.of(" Vendas\u200B ").text)
        assertEquals(160, ChartName.of("a".repeat(160)).text.length)
        for (bad in listOf("", "  ", "a".repeat(161))) {
            assertEquals("Informe um nome de até 160 caracteres", refusal { ChartName.of(bad) }, bad)
        }
    }

    @Test fun aGroupNameIsUniqueWithinItsNature() {
        val id = UUID(0, 9)
        assertEquals(SAME_GROUP, conflict { chart.registerGroup(id, Nature.REVENUE, ChartName.of("SERVICOS")) })
        assertEquals(
            listOf(id, Nature.EXPENSE, "SERVICOS", true, 1),
            state(chart.registerGroup(id, Nature.EXPENSE, ChartName.of("SERVICOS"))),
        )
        assertEquals(SAME_GROUP, conflict { chart.changeGroup(variable, edit("despesas FIXAS")) })
        assertEquals(listOf(fixed.id, Nature.EXPENSE, "DESPESAS FIXAS", true, 2), state(chart.changeGroup(fixed, edit("DESPESAS FIXAS"))))
        // O nome do inativo também conta: reativado, ele ficaria repetido.
        assertEquals(SAME_GROUP, conflict { chart.registerGroup(id, Nature.EXPENSE, ChartName.of("encerrado")) })
    }

    @Test fun anAccountNameIsUniqueWithinItsGroup() {
        val id = accountId(19)
        assertEquals(SAME_ACCOUNT, conflict { chart.registerAccount(id, details(fixed.id, "ALUGUEL")) })
        assertEquals(
            listOf(id.value, variable.id, null, "ALUGUEL", true, 1),
            state(chart.registerAccount(id, details(variable.id, "ALUGUEL"))),
        )
        val water = account(13, fixed, "Água", null)
        val whole = Chart(chart.groups, chart.accounts + water)
        assertEquals(SAME_ACCOUNT, conflict { whole.changeAccount(water, AccountEdit(details(fixed.id, "aluguél"), true, 1)) })
        assertEquals("AGUA", whole.changeAccount(water, AccountEdit(details(fixed.id, "AGUA"), true, 1)).name.text)
    }

    @Test fun aCodeIsOptionalUppercasedAndUnique() {
        assertEquals("REC-01", ChartCode.optional(" rec-01 ")?.text)
        assertEquals("3.1.02", ChartCode.optional("3.1.02")?.text)
        for (blank in listOf(null, "", "  ")) assertNull(ChartCode.optional(blank))
        assertEquals(20, ChartCode.optional("a".repeat(20))?.text?.length)
        for (bad in listOf("a_b", "a b", "ação", "a".repeat(21))) {
            assertEquals("Informe um código de até 20 letras, números, pontos ou hífens", refusal { ChartCode.optional(bad) }, bad)
        }
        val taken = "Já existe uma conta com este código"
        assertEquals(taken, conflict { chart.registerAccount(accountId(19), details(revenue.id, "Vendas", "alu-1")) })
        // O código da inativa também conta, e o nome dela, no grupo: reativada, ela ficaria repetida.
        val idle = account(13, fixed, "Água", "AGU", active = false)
        val withIdle = Chart(chart.groups, chart.accounts + idle)
        assertEquals(taken, conflict { withIdle.registerAccount(accountId(19), details(revenue.id, "Vendas", "agu")) })
        assertEquals(SAME_ACCOUNT, conflict { withIdle.registerAccount(accountId(19), details(fixed.id, "agua")) })
        // Sem código, nenhuma repete a outra; e a própria conta fica com o dela.
        assertNull(chart.registerAccount(accountId(19), details(revenue.id, "Vendas")).code)
        val own = chart.changeAccount(rent, AccountEdit(details(fixed.id, "Aluguel da loja", "alu-1"), true, 1))
        assertEquals(listOf(rent.id.value, fixed.id, "ALU-1", "Aluguel da loja", true, 2), state(own))
    }

    @Test fun anAccountEntersOnlyAnActiveGroup() {
        for (group in listOf(closed.id, UUID(0, 99))) {
            assertEquals(INACTIVE, refusal { chart.registerAccount(accountId(19), details(group, "Vendas")) })
            assertEquals(INACTIVE, refusal { chart.changeAccount(rent, AccountEdit(details(group, "Aluguel"), true, 1)) })
        }
        val edited = chart.changeAccount(old, AccountEdit(details(closed.id, "Multas antigas"), false, 1))
        assertEquals(listOf(old.id.value, closed.id, null, "Multas antigas", false, 2), state(edited))
    }

    @Test fun anAccountStaysWithinItsNature() {
        val message = refusal { chart.changeAccount(rent, AccountEdit(details(revenue.id, "Aluguel"), true, 1)) }
        assertEquals("A conta só muda para um grupo da mesma natureza", message)
        for (account in listOf(rent, old)) {
            val moved = chart.changeAccount(account, AccountEdit(details(variable.id, account.name.text), true, 1))
            assertEquals(variable.id, moved.group)
        }
    }

    @Test fun anEditOfAnotherRevisionIsRefused() {
        val group = group(5, Nature.REVENUE, "Vendas", revision = 2)
        val account = account(15, group, "Balcão", null, revision = 2)
        val chart = Chart(listOf(group), listOf(account))
        for (read in listOf(1, 3)) {
            assertEquals(STALE, conflict { chart.changeGroup(group, edit("Vendas", revision = read)) })
            assertEquals(STALE, conflict { chart.changeAccount(account, AccountEdit(details(group.id, "Balcão"), true, read)) })
        }
        assertEquals(3, chart.changeGroup(group, edit("Vendas", active = false, revision = 2)).revision)
        assertEquals(2, this.chart.changeAccount(rent, AccountEdit(details(fixed.id, "Aluguel"), true, 1)).revision)
    }

    /** Só a passagem de ativo para inativo é inativação; editar o que já está inativo não é outra. */
    @Test fun onlyAnActiveRecordIsDeactivated() {
        val inactive = group(1, Nature.REVENUE, "Serviços", active = false)
        assertTrue(revenue.deactivatedBy(inactive))
        for ((from, to) in listOf(revenue to revenue, inactive to inactive, inactive to revenue)) assertFalse(from.deactivatedBy(to))
        val unused = account(11, fixed, "Aluguel", "ALU-1", active = false)
        assertTrue(rent.deactivatedBy(unused))
        for ((from, to) in listOf(rent to rent, unused to unused, unused to rent)) assertFalse(from.deactivatedBy(to))
    }

    /** O pedido repetido é o mesmo enquanto o cadastro é o que ele criou, e a edição repetida, enquanto é tudo o que ela pediu. */
    @Test fun aReplayComparesEveryField() {
        assertTrue(revenue.replays(Nature.REVENUE, ChartName.of("Serviços")))
        assertFalse(revenue.replays(Nature.EXPENSE, ChartName.of("Serviços")))
        assertFalse(revenue.replays(Nature.REVENUE, ChartName.of("SERVIÇOS")))
        assertFalse(group(1, Nature.REVENUE, "Serviços", revision = 2).replays(Nature.REVENUE, ChartName.of("Serviços")))
        assertTrue(revenue.replays(edit("Serviços")))
        assertFalse(revenue.replays(edit("Vendas")))
        assertFalse(revenue.replays(edit("Serviços", active = false)))

        val same = details(fixed.id, "Aluguel", "ALU-1")
        val others = listOf(same.copy(name = ChartName.of("Água")), same.copy(code = null), same.copy(group = variable.id))
        assertTrue(rent.replays(same))
        assertFalse(account(11, fixed, "Aluguel", "ALU-1", revision = 2).replays(same))
        assertTrue(rent.replays(AccountEdit(same, active = true, revision = 1)))
        assertFalse(rent.replays(AccountEdit(same, active = false, revision = 1)))
        for (other in others) {
            assertFalse(rent.replays(other), "$other")
            assertFalse(rent.replays(AccountEdit(other, active = true, revision = 1)), "$other")
        }
    }

    /** Quem cita a conta a acha mesmo inativa; utilizável, só com ela e o grupo ativos. */
    @Test fun anAccountIsUsableWhileItAndItsGroupAreActive() {
        val idle = account(13, fixed, "Água", null, active = false)
        val whole = Chart(chart.groups, chart.accounts + idle)
        fun summary(account: ChartAccount, group: ChartGroup, usable: Boolean) =
            account.id to ChartAccountSummary(account.id, account.code?.text, account.name.text, group.name.text, group.nature, usable)
        assertEquals(
            mapOf(summary(rent, fixed, usable = true), summary(old, closed, usable = false), summary(idle, fixed, usable = false)),
            whole.summaries(setOf(rent.id, old.id, idle.id, accountId(99))),
        )
        assertEquals(setOf(rent.id), whole.summaries(setOf(rent.id)).keys)
    }
}

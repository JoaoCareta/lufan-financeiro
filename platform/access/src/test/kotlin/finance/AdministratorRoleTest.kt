package finance

import finance.access.domain.AdminPerson
import finance.access.domain.PersonInput
import finance.access.domain.requireAnotherAdministrator
import finance.access.domain.requireRoleKept
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** Quem larga o papel de administrador, e a empresa que nunca fica sem um. */
@Tag("unit")
class AdministratorRoleTest {
    private val ana = UUID(0, 1)
    private val bia = UUID(0, 2)
    private val matriz = CompanyId("matriz")
    private val filial = CompanyId("filial")
    private val demotion = PersonInput("Ana", "ana")

    private fun person(administrator: Boolean) = AdminPerson(ana, "Ana", "ana", administrator, 1, emptyList(), emptyList())

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun anEditThatKeepsOrGivesTheRoleAsksNothing() {
        val promotion = PersonInput("Ana", "ana", administrator = true)
        for ((prior, input) in listOf(true to promotion, false to promotion, false to demotion)) {
            person(prior).requireRoleKept(input, { error("não consulta") }) { error("não consulta") }
        }
    }

    @Test fun onlyTheOwnerDropsTheRoleAndOnlyWhenAnotherStays() {
        val refusal = conflict { person(true).requireRoleKept(demotion, { false }) { error("não consulta") } }
        assertEquals("Um administrador não tira o papel de outro administrador", refusal)
        person(true).requireRoleKept(demotion, { true }) { mapOf(matriz to setOf(ana, bia)) }
        val last = conflict { person(true).requireRoleKept(demotion, { true }) { mapOf(matriz to setOf(ana)) } }
        assertEquals("A empresa precisa de ao menos um administrador", last)
    }

    /** Uma empresa basta para recusar; a que outra pessoa administra sozinha não é desta mudança. */
    @Test fun noCompanyIsLeftWithoutAnAdministrator() {
        requireAnotherAdministrator(ana, emptyMap())
        requireAnotherAdministrator(ana, mapOf(matriz to setOf(ana, bia), filial to setOf(bia)))
        val last = conflict { requireAnotherAdministrator(ana, mapOf(matriz to setOf(ana, bia), filial to setOf(ana))) }
        assertEquals("A empresa precisa de ao menos um administrador", last)
    }
}

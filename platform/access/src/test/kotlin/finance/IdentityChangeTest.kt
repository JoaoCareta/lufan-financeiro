package finance

import finance.access.domain.AdminPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.emailInUse
import finance.access.domain.identityInUse
import finance.access.domain.identityRefused
import finance.access.domain.identityTaken
import finance.access.domain.loginInUse
import finance.access.domain.requireFreeLogin
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** O que uma edição muda na conta da pessoa no diretório de identidades, e as recusas dele. */
@Tag("unit")
class IdentityChangeTest {
    private val password = "x".repeat(12)
    private val prior = AdminPerson(UUID(0, 1), "Ana", "ana", false, 1, emptyList(), emptyList(), email = "ana@x.example")

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun anIdentityChangeKnowsWhatChangedAndKeepsTheLoginRequired() {
        val same = IdentityChange(prior, PersonInput(" Ana "))
        assertTrue(same.none)
        assertFalse(same.renamed)
        assertEquals(listOf(null, null, null, null), with(same) { listOf(newLogin, newName, newEmail, password) })
        assertEquals("ana" to "ana@x.example", same.storedLogin to same.storedEmail)
        val all = IdentityChange(prior, PersonInput(" Bia ", " bia ", temporaryPassword = password, email = " "))
        assertEquals(listOf("bia", "Bia", "", password), with(all) { listOf(newLogin, newName, newEmail, password) })
        assertEquals("Bia", all.name)
        assertEquals("bia" to null, all.storedLogin to all.storedEmail)
        assertTrue(all.renamed)
        assertFalse(all.none)
        for (input in listOf(PersonInput("Ana", "outra"), PersonInput("Bea"), PersonInput("Ana", email = "a@b.example"))) {
            assertTrue(IdentityChange(prior, input).renamed)
        }
        val reset = IdentityChange(prior, PersonInput("Ana", temporaryPassword = password))
        assertFalse(reset.renamed)
        assertFalse(reset.none)
        assertEquals("Informe o login do usuário", refusal { IdentityChange(prior, PersonInput("Ana", " ")) })
        assertNull(IdentityChange(prior.copy(login = ""), PersonInput("Ana", "")).storedLogin)
    }

    /** A senha, o login e o e-mail levam à conta: com a recuperação de senha, quem troca o e-mail entra como o dono. */
    @Test fun onlyTheOwnerChangesHowAnAdministratorSignsIn() {
        val changes = mapOf(
            "Um administrador não redefine a senha de outro administrador" to PersonInput("Ana", temporaryPassword = password),
            "Um administrador não altera o login de outro administrador" to PersonInput("Ana", "outra"),
            "Um administrador não altera o e-mail de outro administrador" to PersonInput("Ana", email = "outra@x.example"),
        )
        for ((message, input) in changes) {
            val change = IdentityChange(prior, input)
            change.requireOwner({ true }) { error("não consulta") }
            change.requireOwner({ false }) { false }
            assertEquals(message, conflict { change.requireOwner({ false }) { true } })
        }
        // O nome não leva à conta, e reenviar o login e o e-mail gravados não os muda.
        IdentityChange(prior, PersonInput("Bia", "ana", email = "ana@x.example")).requireOwner({ error("não consulta") }) { true }
    }

    /** O diretório de identidades só traz o status; a recusa e a mensagem têm nome aqui. */
    @Test fun directoryRefusalsHaveNames() {
        requireFreeLogin(false)
        assertEquals("Login já cadastrado", conflict { requireFreeLogin(true) })
        assertEquals("Login em uso", loginInUse().message)
        assertEquals("E-mail em uso", emailInUse().message)
        assertEquals("Login ou e-mail em uso", identityInUse().message)
        assertEquals("Cadastro recusado pelo diretório", identityRefused().message)
        val reasons = mapOf(
            "same email" to "E-mail em uso",
            "same username" to "Login em uso",
            "same username or email" to "Login ou e-mail em uso",
            "" to "Login ou e-mail em uso",
        )
        reasons.forEach { (reason, message) -> assertEquals(message, identityTaken(reason).message) }
    }
}

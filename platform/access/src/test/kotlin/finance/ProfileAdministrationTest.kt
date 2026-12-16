package finance

import finance.access.domain.ProfileInput
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** Os comandos de perfil: travam antes de ler, gravam, auditam e publicam. */
@Tag("unit")
class ProfileAdministrationTest {
    private val access = AccessFixture()
    private val matriz = access.matriz
    private val boss = access.person(UUID(0, 1), "chefe", listOf(matriz, access.filial), administrator = true)
    private val profiles = access.profileService
    private val input = ProfileInput("Consulta", "Escritório", setOf("parties.open"), id = UUID(0, 5))
    private val lock = "trava o grupo de matriz"
    private val published = "publica AdministrationChanged(company=matriz)"
    private val stale = "Este cadastro mudou; recarregue antes de salvar"
    private val taken = "Já existe um perfil com esse nome"

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun aProfileIsCreatedOnceWithItsHistory() {
        val profile = profiles.createProfile(boss, matriz, input)
        assertEquals(listOf(lock, "grava o perfil", "audita access.rule", "audita profile.create", published), access.journal)
        assertEquals("access.rule matriz/${profile.id}/parties.open allowed inherit → allow", access.trail.first())
        access.journal.clear()
        assertEquals(profile, profiles.createProfile(boss, matriz, input))
        assertEquals(listOf(lock), access.journal)
        assertEquals(stale, conflict { profiles.createProfile(boss, matriz, input.copy(name = "Outro")) })
        assertEquals(stale, conflict { profiles.createProfile(boss, access.filial, input) })
        assertEquals(taken, conflict { profiles.createProfile(boss, matriz, input.copy(id = null)) })
        assertNotEquals(profile.id, profiles.createProfile(boss, matriz, input.copy(name = "Outro", id = null)).id)
    }

    @Test fun anEditChecksTheRevisionAndTheName() {
        val profile = profiles.createProfile(boss, matriz, input)
        profiles.createProfile(boss, matriz, ProfileInput("Cadastro", rights = setOf("parties.open")))
        val edited = profiles.updateProfile(boss, matriz, profile.id, input.copy(name = "Leitura", revision = 1))
        assertEquals("Leitura" to 2, edited.name to edited.revision)
        assertEquals("profile.update matriz/${profile.id} allowed Administração de acessos", access.trail.last())
        assertEquals(stale, conflict { profiles.updateProfile(boss, matriz, profile.id, input.copy(revision = 1)) })
        assertEquals(taken, conflict { profiles.updateProfile(boss, matriz, profile.id, input.copy(name = "cadastro", revision = 2)) })
        assertThrows<DomainError.Invalid> { profiles.updateProfile(boss, matriz, profile.id, ProfileInput("Vazio", revision = 2)) }
    }

    @Test fun aRemovedProfileIsGoneAndAudited() {
        val profile = profiles.createProfile(boss, matriz, input)
        assertEquals(stale, conflict { profiles.deleteProfile(boss, matriz, profile.id, 2) })
        access.journal.clear()
        profiles.deleteProfile(boss, matriz, profile.id, 1)
        assertEquals(listOf(lock, "remove o perfil", "audita profile.remove", published), access.journal)
        val missing = assertThrows<DomainError.NotFound> { profiles.deleteProfile(boss, matriz, profile.id, 1) }
        assertEquals("Perfil não encontrado", missing.message)
    }

    @Test fun onlyAnAdministratorWrites() {
        val reader = access.person(UUID(0, 2), "leitor", listOf(matriz))
        assertThrows<DomainError.Forbidden> { profiles.createProfile(reader, matriz, input) }
        assertThrows<DomainError.Forbidden> { profiles.updateProfile(reader, matriz, UUID(0, 5), input) }
        assertThrows<DomainError.Forbidden> { profiles.deleteProfile(reader, matriz, UUID(0, 5), 1) }
        assertTrue(access.profileRows.isEmpty())
    }
}

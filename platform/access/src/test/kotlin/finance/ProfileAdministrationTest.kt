package finance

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
    private val input = profileInput("Consulta", "Escritório", setOf("parties.open"))
    private val key = UUID(0, 5)
    private val lock = "trava o grupo de matriz"
    private val published = "publica AdministrationChanged(company=matriz)"
    private val stale = "Este cadastro mudou; recarregue antes de salvar"
    private val taken = "Já existe um perfil com esse nome"

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun aProfileIsCreatedOnceWithItsHistory() {
        val profile = profiles.createProfile(boss, matriz, key, input)
        assertEquals(listOf(lock, "grava o perfil", "audita access.rule", "audita profile.create", published), access.journal)
        assertEquals("access.rule matriz/${profile.id}/parties.open allowed inherit → allow", access.trail.first())
        access.journal.clear()
        assertEquals(profile, profiles.createProfile(boss, matriz, key, input))
        assertEquals(listOf(lock), access.journal)
        assertEquals(stale, conflict { profiles.createProfile(boss, matriz, key, input.copy(name = "Outro")) })
        assertEquals(stale, conflict { profiles.createProfile(boss, access.filial, key, input) })
        assertEquals(taken, conflict { profiles.createProfile(boss, matriz, null, input) })
        assertNotEquals(profile.id, profiles.createProfile(boss, matriz, null, input.copy(name = "Outro")).id)
    }

    @Test fun anEditChecksTheRevisionAndTheName() {
        val profile = profiles.createProfile(boss, matriz, key, input)
        profiles.createProfile(boss, matriz, null, profileInput("Cadastro", rights = setOf("parties.open")))
        val edited = profiles.updateProfile(boss, matriz, profile.id, 1, input.copy(name = "Leitura"))
        assertEquals("Leitura" to 2, edited.name to edited.revision)
        assertEquals("profile.update matriz/${profile.id} allowed Administração de acessos", access.trail.last())
        access.journal.clear()
        assertEquals(edited, profiles.updateProfile(boss, matriz, profile.id, 1, input.copy(name = "Leitura")))
        assertEquals(listOf(lock), access.journal)
        assertEquals(stale, conflict { profiles.updateProfile(boss, matriz, profile.id, 1, input) })
        assertEquals(taken, conflict { profiles.updateProfile(boss, matriz, profile.id, 2, input.copy(name = "cadastro")) })
        assertThrows<DomainError.Invalid> { profiles.updateProfile(boss, matriz, profile.id, 2, profileInput("Vazio")) }
    }

    @Test fun aRemovedProfileIsGoneAndAudited() {
        val profile = profiles.createProfile(boss, matriz, key, input)
        assertEquals(stale, conflict { profiles.deleteProfile(boss, matriz, profile.id, 2) })
        access.journal.clear()
        profiles.deleteProfile(boss, matriz, profile.id, 1)
        assertEquals(listOf(lock, "remove o perfil", "audita profile.remove", published), access.journal)
        // A exclusão reenviada responde como a primeira só a quem a fez, e não grava outra vez.
        access.journal.clear()
        profiles.deleteProfile(boss, matriz, profile.id, 1)
        assertEquals(listOf(lock), access.journal)
        val other = access.person(UUID(0, 3), "gerente", listOf(matriz), administrator = true)
        for ((actor, id) in listOf(other to profile.id, boss to UUID(0, 6))) {
            val missing = assertThrows<DomainError.NotFound> { profiles.deleteProfile(actor, matriz, id, 1) }
            assertEquals("Perfil não encontrado", missing.message)
        }
    }

    @Test fun onlyAnAdministratorWrites() {
        val reader = access.person(UUID(0, 2), "leitor", listOf(matriz))
        assertThrows<DomainError.Forbidden> { profiles.createProfile(reader, matriz, key, input) }
        assertThrows<DomainError.Forbidden> { profiles.updateProfile(reader, matriz, key, 1, input) }
        assertThrows<DomainError.Forbidden> { profiles.deleteProfile(reader, matriz, key, 1) }
        assertTrue(access.profileRows.isEmpty())
    }
}

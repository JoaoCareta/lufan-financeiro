package finance

import finance.access.domain.AccessDenied
import finance.access.domain.Decision
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.access.domain.personId
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** Os comandos de pessoa: travam antes de ler, gravam, auditam, publicam e só então mudam o diretório. */
@Tag("unit")
class PersonAdministrationTest {
    private val access = AccessFixture()
    private val matriz = access.matriz
    private val filial = access.filial
    private val bossId = UUID(0, 1)
    private val anaId = UUID(0, 2)
    private val boss = access.person(bossId, "chefe", listOf(matriz, filial), administrator = true)
    private val key = UUID(0, 9)
    private val password = "x".repeat(12)
    private val open = PersonRule("parties.open", Decision.ALLOW)
    private val contacts = PersonRule("parties.data.contacts", Decision.ALLOW)
    private val lock = "trava o grupo de matriz"
    private val published = "publica AdministrationChanged(company=matriz)"
    private val publishedInBoth = listOf(published, "publica AdministrationChanged(company=filial)")
    private val stale = "Este cadastro mudou; recarregue antes de salvar"

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    private fun denied(block: () -> Unit) = assertThrows<AccessDenied>(block).let { "${it.action} ${it.target}" }

    private fun newcomer(name: String, login: String, profile: UUID? = null, vararg rules: PersonRule) =
        personInput(name, login, temporaryPassword = password, profileId = profile, rules = rules.toList())

    /** Uma edição inteira, com o e-mail que [AccessFixture.person] dá a quem tem o [login]. */
    private fun edit(
        name: String,
        login: String,
        administrator: Boolean = false,
        rules: List<PersonRule> = emptyList(),
        password: String? = null,
    ) = personInput(name, login, administrator, rules, password, email = "$login@x.example")

    private fun create(input: PersonInput, request: UUID? = key) = access.people.createPerson(boss, matriz, request, input)

    private fun update(id: UUID, input: PersonInput, revision: Int = 1) = access.people.updatePerson(boss, matriz, id, revision, input)

    @Test fun aNewPersonIsWrittenAfterTheLockAndPublishedLast() {
        val profile = access.profileService.createProfile(boss, matriz, null, profileInput("Consulta", rights = setOf("parties.open")))
        access.journal.clear()
        val person = create(newcomer("Ana", "ana", profile = profile.id, rules = arrayOf(contacts)))
        assertEquals(personId(access.group, key), person.id)
        assertEquals(listOf("Ana", "ana", 1, profile.id), with(person) { listOf(name, login, revision, profileId) })
        assertEquals(listOf(contacts), person.rules)
        val writes = listOf("cria o login", "cria a conta", "cria a pessoa")
        val audits = listOf("audita access.profile", "audita access.rule", "audita account.create")
        assertEquals(listOf(lock) + writes + audits + published, access.journal)
        assertTrue("account.create matriz/${person.id} allowed Administração de acessos" in access.trail)
        assertTrue("access.rule matriz/${person.id}/parties.data.contacts allowed inherit → allow" in access.trail)
    }

    /** Dois cliques em "Salvar" criam uma pessoa só; a mesma chave com outro conteúdo, ou noutra empresa, é conflito. */
    @Test fun aRepeatedCreationReturnsThePersonWithoutAnotherWrite() {
        val ana = newcomer("Ana", "ana")
        val person = create(ana)
        access.journal.clear()
        assertEquals(person, create(ana))
        assertEquals(listOf(lock), access.journal)
        assertEquals(stale, conflict { create(newcomer("Bia", "ana")) })
        assertEquals(stale, conflict { access.people.createPerson(boss, filial, key, ana) })
        // Sem a chave da tela, cada pedido é uma pessoa.
        val others = listOf("caio", "caio.b").map { create(newcomer("Caio", it), request = null).id }
        assertEquals(3, (others + person.id).toSet().size)
    }

    @Test fun aRefusedCreationNeverReachesTheDirectory() {
        assertThrows<DomainError.Invalid> { create(newcomer("Bia", "bia", rules = arrayOf(contacts))) }
        assertThrows<DomainError.Invalid> { create(newcomer(" ", "bia")) }
        assertThrows<DomainError.Invalid> { create(personInput("Bia", "bia")) }
        assertEquals("Login já cadastrado", conflict { create(newcomer("Bia", "chefe")) })
        val missing = assertThrows<DomainError.NotFound> { create(newcomer("Bia", "bia", profile = UUID(0, 7))) }
        assertEquals("Perfil não encontrado", missing.message)
        assertEquals(setOf(lock), access.journal.toSet())
    }

    @Test fun onlyAnAdministratorWrites() {
        val reader = access.person(anaId, "ana", listOf(matriz))
        assertEquals("admin.open matriz", denied { access.people.createPerson(reader, matriz, key, newcomer("Bia", "bia")) })
        assertEquals("admin.open matriz", denied { access.people.updatePerson(reader, matriz, bossId, 1, edit("Chefe", "chefe")) })
        assertEquals("admin.open matriz", denied { access.people.deletePerson(reader, matriz, bossId, 1) })
        assertEquals(setOf(lock), access.journal.toSet())
    }

    /** O nome vale em todas as empresas da pessoa: todas avançam a revisão, gravam e publicam, e o diretório muda por último. */
    @Test fun anEditAdvancesTheRevisionAndTheDirectoryComesLast() {
        access.person(anaId, "ana", listOf(matriz, filial))
        val edited = update(anaId, edit("Ana Maria", "ana"))
        assertEquals("Ana Maria" to 2, edited.name to edited.revision)
        assertEquals(2, access.held.getValue(filial to anaId).revision)
        val writes = listOf("grava a conta", "grava a pessoa", "audita account.update", "audita account.update")
        assertEquals(listOf(lock) + writes + publishedInBoth + "muda o login de assunto-ana", access.journal)
        val line = { company: String -> "account.update $company/$anaId allowed name=Ana → Ana Maria" }
        assertEquals(listOf(line("matriz"), line("filial")), access.trail)
        assertEquals(stale, conflict { update(anaId, edit("Ana", "ana")) })
        assertEquals("Login já cadastrado", conflict { update(anaId, edit("Ana", "chefe"), revision = 2) })
        val missing = assertThrows<DomainError.NotFound> { update(UUID(0, 8), edit("Ana", "ana")) }
        assertEquals("Pessoa não encontrada", missing.message)
    }

    /** A resposta se perdeu e a tela reenvia: a pessoa volta como está, sem outra gravação, linha, fato nem pedido ao diretório. */
    @Test fun aRepeatedEditReturnsThePersonWithoutAnotherWrite() {
        access.person(anaId, "ana", listOf(matriz))
        val input = edit("Ana Maria", "ana.maria", rules = listOf(open))
        val edited = update(anaId, input)
        access.journal.clear()
        assertEquals(edited, update(anaId, input))
        assertEquals(listOf(lock), access.journal)
        assertEquals(stale, conflict { update(anaId, edit("Ana Maria", "ana.maria")) })
        val reset = edit("Ana Maria", "ana.maria", rules = listOf(open), password = password)
        assertEquals(3, update(anaId, reset, revision = 2).revision)
        assertEquals(stale, conflict { update(anaId, reset, revision = 2) })
    }

    /** Só as regras mudam: elas são desta empresa, e nem a conta nem o diretório se mexem. */
    @Test fun aChangeOfAccessStaysInTheCompany() {
        access.person(anaId, "ana", listOf(matriz, filial))
        val manager = access.person(UUID(0, 3), "gerente", listOf(matriz), administrator = true)
        val edited = access.people.updatePerson(manager, matriz, anaId, 1, edit("Ana", "ana", rules = listOf(open)))
        assertEquals(listOf(open), edited.rules)
        assertEquals(listOf(lock, "grava a pessoa", "audita access.rule", "audita account.update", published), access.journal)
        assertEquals(1, access.held.getValue(filial to anaId).revision)
        // Mudar o nome ou remover a pessoa exige administrar também a filial.
        assertEquals("admin.open filial", denied { access.people.updatePerson(manager, matriz, anaId, 2, edit("Bia", "ana")) })
        assertEquals("admin.open filial", denied { access.people.deletePerson(manager, matriz, anaId, 2) })
        assertEquals("Ana" to "ana", with(access.saved.getValue(anaId)) { name to login })
    }

    /** O que já faltava, por um perfil que encolheu, não impede a edição; a falta que ela mesma abre, sim. */
    @Test fun anEditIsHeldOnlyByTheGapItOpens() {
        access.person(anaId, "ana", listOf(matriz))
        val input = edit("Ana", "ana", rules = listOf(contacts))
        assertThrows<DomainError.Invalid> { update(anaId, input) }
        access.held[matriz to anaId] = AccessFixture.Policy(false, null, listOf(contacts))
        assertEquals(2, update(anaId, input).revision)
    }

    @Test fun anAdministratorChangesTheirOwnSignInButNotAnotherAdministrators() {
        access.person(anaId, "ana", listOf(matriz), administrator = true)
        val takeover = edit("Ana", "ana", administrator = true, password = password)
        val refusal = conflict { update(anaId, takeover) }
        assertEquals("Um administrador não redefine a senha de outro administrador", refusal)
        val own = edit("Chefe", "chefe.novo", administrator = true, password = password)
        assertEquals("chefe.novo" to 2, with(update(bossId, own)) { login to revision })
        assertTrue("account.password.reset matriz/$bossId allowed Administração de acessos" in access.trail)
    }

    /** Rebaixar outro administrador abriria caminho para, na edição seguinte, trocar a senha dele: só ele larga o papel. */
    @Test fun onlyTheOwnerDropsTheAdministratorRoleAndNeverTheLastOne() {
        access.person(anaId, "ana", listOf(matriz), administrator = true)
        val refusal = conflict { update(anaId, edit("Ana", "ana")) }
        assertEquals("Um administrador não tira o papel de outro administrador", refusal)
        assertEquals(setOf(lock), access.journal.toSet())
        assertFalse(update(bossId, edit("Chefe", "chefe")).administrator)
        // O chefe ainda administra a filial, sozinho: lá ele não larga o papel.
        val last = conflict { access.people.updatePerson(boss, filial, bossId, 1, edit("Chefe", "chefe")) }
        assertEquals("A empresa precisa de ao menos um administrador", last)
        assertTrue(access.held.getValue(filial to bossId).administrator)
    }

    @Test fun theLastAdministratorOfAnyCompanyIsNotRemovedEvenByThemselves() {
        access.person(anaId, "ana", listOf(matriz), administrator = true)
        val last = conflict { access.people.deletePerson(boss, matriz, bossId, 1) }
        assertEquals("A empresa precisa de ao menos um administrador", last)
        assertEquals(listOf(lock), access.journal)
        access.held[filial to anaId] = AccessFixture.Policy(true, null, emptyList())
        access.people.deletePerson(boss, matriz, bossId, 1)
        assertEquals(setOf(matriz to anaId, filial to anaId), access.held.keys)
    }

    @Test fun aDirectoryRefusalReachesTheCallerToUndoTheTransaction() {
        access.person(anaId, "ana", listOf(matriz))
        access.directoryRefusal = DomainError.Unavailable("Diretório de identidades indisponível")
        assertThrows<DomainError.Unavailable> { update(anaId, edit("Bia", "ana")) }
        assertThrows<DomainError.Unavailable> { create(newcomer("Caio", "caio")) }
        assertTrue("cria a conta" !in access.journal)
    }

    @Test fun aRemovedPersonLeavesEveryCompanyAndTheLoginIsDisabledLast() {
        access.person(anaId, "ana", listOf(matriz, filial))
        assertEquals(stale, conflict { access.people.deletePerson(boss, matriz, anaId, 2) })
        access.journal.clear()
        access.people.deletePerson(boss, matriz, anaId, 1)
        assertEquals(setOf(matriz to bossId, filial to bossId), access.held.keys)
        val writes = listOf(lock, "remove a conta", "audita account.remove", "audita account.remove")
        assertEquals(writes + publishedInBoth + "desativa o login de assunto-ana", access.journal)
        val line = { company: String -> "account.remove $company/$anaId allowed Administração de acessos" }
        assertEquals(listOf(line("matriz"), line("filial")), access.trail)
    }

    /** A exclusão reenviada responde como a primeira só a quem a fez: para os outros, a pessoa não existe. */
    @Test fun aRepeatedRemovalIsAnsweredLikeTheFirstOnlyToWhoRemoved() {
        access.person(anaId, "ana", listOf(matriz))
        val other = access.person(UUID(0, 3), "gerente", listOf(matriz), administrator = true)
        access.people.deletePerson(boss, matriz, anaId, 1)
        access.journal.clear()
        access.people.deletePerson(boss, matriz, anaId, 1)
        assertEquals(listOf(lock), access.journal)
        fun missing(by: Actor, company: CompanyId, id: UUID) = assertEquals(
            "Pessoa não encontrada",
            assertThrows<DomainError.NotFound> {
                access.people.deletePerson(by, company, id, 1)
            }.message,
        )
        missing(other, matriz, anaId)
        missing(boss, filial, anaId)
        missing(boss, matriz, UUID(0, 8))
    }
}

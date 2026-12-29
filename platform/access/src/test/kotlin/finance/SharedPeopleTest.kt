package finance

import finance.access.domain.AdminPerson
import finance.access.domain.Decision
import finance.access.domain.DirectoryPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PeopleSource
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/**
 * As pessoas mantidas no ERP: cada ação da administração, com um diretório que reprova o teste a qualquer gravação
 * ([AccessFixture.source]). Daqui, o login do ERP só é consultado.
 */
@Tag("unit")
class SharedPeopleTest {
    private val access = AccessFixture().apply { source = PeopleSource.SHARED }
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
    private val stale = "Este cadastro mudou; recarregue antes de salvar"
    private val kept = "Os dados de login são mantidos no ERP"

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    private fun invalid(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    /** Alguém com login ativo no ERP. */
    private fun signUp(login: String, name: String = "Ana do ERP", email: String = "ana@erp.example", subject: String = "erp-$login") {
        access.signedUp[login] = DirectoryPerson(subject, login, name, email)
    }

    /** O que a tela envia ao incluir: só o login e o acesso. */
    private fun only(login: String, vararg rules: PersonRule) = personInput("", login, rules = rules.toList())

    private fun create(input: PersonInput, request: UUID = key) = access.people.createPerson(boss, matriz, request, input)

    private fun edit(
        name: String = "Ana",
        login: String = "ana",
        email: String = "ana@x.example",
        password: String? = null,
        administrator: Boolean = false,
        rules: List<PersonRule> = emptyList(),
    ) = personInput(name, login, administrator, rules, password, email = email)

    private fun update(id: UUID, input: PersonInput) = access.people.updatePerson(boss, matriz, id, 1, input)

    @Test fun aNewPersonIsLinkedToTheLoginTheyAlreadyHave() {
        signUp("ana")
        val ana = create(personInput("Nome enviado", " ana ", rules = listOf(open), email = "enviado@x.example"))
        assertEquals(listOf("Ana do ERP", "ana", "ana@erp.example", 1), with(ana) { listOf(name, login, email, revision) })
        assertEquals(listOf(open), ana.rules)
        assertEquals(Actor(access.issuer, "erp-ana"), access.saved.getValue(ana.id).identity)
        val writes = listOf("procura ana no ERP", "cria a conta", "cria a pessoa", "audita access.rule", "audita account.create")
        assertEquals(listOf(lock) + writes + published, access.journal)
    }

    @Test fun whoHasNoActiveLoginThereIsNotIncluded() {
        val missing = assertThrows<DomainError.NotFound> { create(only("ana")) }
        assertEquals("Login não encontrado no ERP", missing.message)
        assertEquals(listOf(lock, "procura ana no ERP"), access.journal)
        assertEquals(setOf(bossId), access.saved.keys)
    }

    /** Sem o diretório não se sabe quem é a pessoa: a falha sai como é, e nada fica gravado. */
    @Test fun withoutTheDirectoryNobodyIsIncluded() {
        signUp("ana")
        val outage = DomainError.Unavailable("Diretório de identidades indisponível")
        access.directoryRefusal = outage
        assertSame(outage, assertThrows<DomainError.Unavailable> { create(only("ana")) })
        assertEquals(setOf(bossId), access.saved.keys)
        assertEquals(listOf(lock, "procura ana no ERP"), access.journal)
    }

    /** A senha é recusada com o motivo, qualquer que seja o tamanho dela; o login e o acesso passam pelas regras de sempre. */
    @Test fun aRefusedInclusionNeverReachesTheDirectory() {
        signUp("ana")
        for (sent in listOf(password, "curta")) {
            val refusal = invalid { create(personInput("Ana", "ana", temporaryPassword = sent)) }
            assertEquals("Esta pessoa é cadastrada no ERP; informe só o login", refusal)
        }
        val malformed = "Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado"
        assertEquals(malformed, invalid { create(only("Ana*")) })
        assertEquals("Regra repetida", invalid { create(only("ana", open, open)) })
        assertEquals("Marque Consultar em Parceiros para Documentos e contatos", invalid { create(only("ana", contacts)) })
        assertEquals("Login já cadastrado", conflict { create(only("chefe")) })
        assertEquals(setOf(lock), access.journal.toSet())
    }

    /** O reenvio devolve a pessoa mesmo que o ERP já lhe tenha mudado o nome: o que se compara é o que a tela enviou. */
    @Test fun aRepeatedInclusionReturnsThePersonWithoutAnotherSearch() {
        signUp("ana")
        val ana = create(only("ana", open))
        signUp("ana", name = "Ana Maria", email = "")
        access.journal.clear()
        assertEquals(ana, create(only("ana", open)))
        assertEquals(stale, conflict { create(only("ana")) })
        assertEquals(stale, conflict { create(only("bia", open)) })
        assertEquals("Login já cadastrado", conflict { create(only("ana", open), request = UUID(0, 8)) })
        assertEquals(setOf(lock), access.journal.toSet())
        assertEquals(setOf(bossId, ana.id), access.saved.keys)
    }

    /** Quem trocou de login no ERP continua o mesmo: incluir pelo login novo seria cadastrar a pessoa duas vezes. */
    @Test fun whoChangedTheirLoginThereIsNotIncludedTwice() {
        access.person(anaId, "ana", listOf(filial))
        signUp("ana.maria", subject = "assunto-ana")
        assertEquals("Login já cadastrado", conflict { create(only("ana.maria")) })
        assertEquals(setOf(bossId, anaId), access.saved.keys)
    }

    /** Sem nome no ERP, a pessoa aparece pelo login; o que não cabe no cadastro daqui se corrige lá. */
    @Test fun whatComesFromThereFollowsTheRulesOfTheRecord() {
        for (blank in listOf("", " \u200B")) {
            signUp("ana", name = blank, email = "")
            val ana = create(only("ana"), request = UUID.randomUUID())
            assertEquals("ana" to "", ana.name to ana.email)
            access.people.deletePerson(boss, matriz, ana.id, 1)
        }
        signUp("ana", name = "A".repeat(129))
        assertEquals("O nome deste login no ERP passa de 128 caracteres; corrija no ERP", invalid { create(only("ana")) })
        signUp("ana", email = "ana@")
        assertEquals("O e-mail deste login no ERP não é válido; corrija no ERP", invalid { create(only("ana")) })
        signUp("ana", name = "A".repeat(128))
        assertEquals(128, create(only("ana")).name.length)
    }

    /** Nem o próprio administrador os muda por aqui. */
    @Test fun theLoginDataIsOnlyChangedInTheOtherSystem() {
        access.person(anaId, "ana", listOf(matriz))
        val changes = listOf(edit(name = "Bia"), edit(login = "bia"), edit(email = ""), edit(password = password))
        for (change in changes) assertEquals(kept, conflict { update(anaId, change) })
        val own = edit("Chefe", "chefe", "chefe@x.example", password, administrator = true)
        assertEquals(kept, conflict { update(bossId, own) })
        assertEquals(setOf(lock), access.journal.toSet())
        assertEquals("Ana" to "ana", with(access.saved.getValue(anaId)) { name to login })
    }

    @Test fun roleProfileAndRulesStayFree() {
        val profile = access.profileService.createProfile(boss, matriz, null, profileInput("Consulta", rights = setOf("parties.open")))
        access.person(anaId, "ana", listOf(matriz))
        access.journal.clear()
        val input = PersonInput("Ana", "ana", false, listOf(contacts), null, profile.id, "ana@x.example")
        val edited = update(anaId, input)
        assertEquals(listOf(profile.id, listOf(contacts), 2), with(edited) { listOf(profileId, rules, revision) })
        val audits = listOf("audita access.profile", "audita access.rule", "audita account.update")
        assertEquals(listOf(lock, "grava a pessoa") + audits + published, access.journal)
        assertTrue(access.people.updatePerson(boss, matriz, anaId, 2, edit(administrator = true)).administrator)
    }

    /** Excluir tira a pessoa de todas as empresas daqui, e o login dela continua valendo no ERP. */
    @Test fun aRemovalLeavesTheLoginAlone() {
        access.person(anaId, "ana", listOf(matriz, filial))
        access.people.deletePerson(boss, matriz, anaId, 1)
        assertEquals(setOf(matriz to bossId, filial to bossId), access.held.keys)
        val writes = listOf("remove a conta", "audita account.remove", "audita account.remove")
        assertEquals(listOf(lock) + writes + published + "publica AdministrationChanged(company=filial)", access.journal)
    }

    /** O login é o mesmo de antes, e a conta é outra: a removida continua no histórico com o nome que tinha. */
    @Test fun whoWasRemovedMayComeBack() {
        signUp("ana")
        val first = create(only("ana", open))
        access.people.deletePerson(boss, matriz, first.id, 1)
        val second = create(only("ana"), request = UUID(0, 8))
        assertNotEquals(first.id, second.id)
        assertEquals(Actor(access.issuer, "erp-ana"), access.saved.getValue(second.id).identity)
        assertEquals("Ana do ERP" to null, with(access.saved.getValue(first.id)) { name to login })
    }

    /** Mesmo chamada fora da ordem do comando, a gravação para na regra, e não no diretório. */
    @Test fun noWriteToTheDirectoryGoesAroundTheRule() {
        access.person(anaId, "ana", listOf(matriz))
        val prior = AdminPerson(anaId, "Ana", "ana", false, 1, emptyList(), emptyList(), email = "ana@x.example")
        assertEquals(kept, conflict { access.identity.send(access.source, anaId, IdentityChange(prior, edit(name = "Bia"))) })
        access.identity.send(access.source, anaId, IdentityChange(prior, edit()))
        access.identity.disable(access.source, anaId)
        assertFalse(access.journal.any { "login" in it })
    }
}

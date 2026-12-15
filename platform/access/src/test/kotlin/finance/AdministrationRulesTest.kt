package finance

import finance.access.domain.AdminPerson
import finance.access.domain.AdminProfile
import finance.access.domain.Decision
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.access.domain.ProfileInput
import finance.access.domain.grants
import finance.access.domain.personChanges
import finance.access.domain.personId
import finance.access.domain.replayedCreation
import finance.access.domain.requireRevision
import finance.access.domain.staleRecord
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** Regras do cadastro de pessoa e de perfil, sem banco: validação, repetição idempotente e trilha de auditoria. */
@Tag("unit")
class AdministrationRulesTest {
    private val password = "x".repeat(12)
    private val open = PersonRule("parties.open", Decision.ALLOW)
    private val write = PersonRule("parties.write", Decision.DENY)

    private fun uuid(n: Int) = UUID.fromString("00000000-0000-0000-0000-%012d".format(n))

    private fun person(name: String = "Ana", login: String = "ana", email: String = "") =
        AdminPerson(uuid(1), name, login, false, 1, emptyList(), emptyList(), email = email)

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    /** O id nasce no servidor: a mesma chave de reenvio dá a mesma pessoa no grupo e outra fora dele. */
    @Test fun aPersonIdDependsOnTheGroupAndTheRequestKey() {
        assertEquals(personId(GroupId("a"), uuid(1)), personId(GroupId("a"), uuid(1)))
        assertNotEquals(personId(GroupId("a"), uuid(1)), personId(GroupId("b"), uuid(1)))
        assertNotEquals(personId(GroupId("a"), uuid(1)), personId(GroupId("a"), uuid(2)))
    }

    @Test fun inputsKeepWhatArrivedAndThePasswordStaysOutOfTheText() {
        val input = PersonInput(" Ana ", " ana ", revision = 3, id = uuid(1), temporaryPassword = password, email = " ana@x.example ")
        assertEquals(listOf(" Ana ", " ana ", password, " ana@x.example "), with(input) { listOf(name, login, temporaryPassword, email) })
        assertEquals(3 to uuid(1), input.revision to input.id)
        assertEquals(listOf("Ana", "ana", "ana@x.example"), with(input) { listOf(trimmedName, trimmedLogin, trimmedEmail) })
        assertEquals("", PersonInput("Ana").trimmedLogin)
        assertEquals("ana@x.example", PersonInput("Ana", email = "\u200Bana@x\u200B.example ").trimmedEmail)
        assertFalse(password in input.toString())
        val profile = ProfileInput(" Líder ", " Escritório ", revision = 4, id = uuid(2))
        assertEquals(listOf<Any?>(" Líder ", " Escritório ", 4, uuid(2)), with(profile) { listOf(name, description, revision, id) })
        val pasted = ProfileInput("Lí\u200Bder \u200B", "\u200BEscritório")
        assertEquals("Líder" to "Escritório", pasted.trimmedName to pasted.trimmedDescription)
    }

    @Test fun personNameLoginAndPasswordHaveBounds() {
        PersonInput(" Ana ", " ana ").validate()
        PersonInput("A".repeat(128), "l".repeat(64), temporaryPassword = password).validate()
        PersonInput("Ana", temporaryPassword = "x".repeat(128)).validate()
        PersonInput("A", "a.b_c-1").validate()
        assertEquals("Ana", PersonInput("A​na").trimmedName)
        for (name in listOf("   ", "​", "A".repeat(129))) assertEquals("Nome inválido", refusal { PersonInput(name).validate() })
        for (login in listOf("l".repeat(65), "ab", "Ana", "a​dmin", "ana silva", "ana\u0007")) {
            assertEquals(
                "Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado",
                refusal { PersonInput("Ana", login).validate() },
            )
        }
        for (length in listOf(11, 129)) {
            assertEquals(
                "Use de 12 a 128 caracteres na senha temporária",
                refusal { PersonInput("Ana", temporaryPassword = "x".repeat(length)).validate() },
            )
        }
        assertEquals("Regra repetida", refusal { PersonInput("Ana", rules = listOf(open, open)).validate() })
    }

    @Test fun emailIsOptionalButMustLookLikeAnAddress() {
        for (email in listOf(null, "", "  ", " ana@empresa.example ", "a@b.co", "a".repeat(242) + "@empresa.com")) {
            PersonInput("Ana", email = email).validate()
        }
        val wrong = listOf("ana", "ana@", "@empresa.example", "ana@empresa", "ana silva@empresa.example", "a".repeat(243) + "@empresa.com")
        for (email in wrong) assertEquals("E-mail inválido", refusal { PersonInput("Ana", email = email).validate() }, email)
    }

    /** O diretório recusa a senha igual ao login sem dizer o motivo: a regra nasce aqui, no cadastro e na edição. */
    @Test fun theTemporaryPasswordDiffersFromTheLogin() {
        val message = "Use uma senha temporária diferente do login"
        val login = "ana.oliveira.1"
        for (same in listOf(login, login.uppercase())) {
            assertEquals(message, refusal { PersonInput("Ana", login, temporaryPassword = same).validate() })
        }
        PersonInput("Ana", login, temporaryPassword = "ana.oliveira.12").validate()
        // A edição sem login compara com o login gravado.
        val prior = person(login = login)
        assertEquals(message, refusal { IdentityChange(prior, PersonInput("Ana", temporaryPassword = login)) })
        assertEquals("ana.oliveira.12", IdentityChange(prior, PersonInput("Ana", temporaryPassword = "ana.oliveira.12")).password)
    }

    @Test fun aNewPersonNeedsALoginAndAPassword() {
        PersonInput("Ana", "ana", temporaryPassword = password).requireCredentials()
        val message = "Informe um login e uma senha temporária entre 12 e 128 caracteres"
        assertEquals(message, refusal { PersonInput("Ana", " ", temporaryPassword = password).requireCredentials() })
        assertEquals(message, refusal { PersonInput("Ana", "ana").requireCredentials() })
    }

    /** As regras da pessoa valem junto com o perfil escolhido; o administrador alcança tudo, e as dele não pedem nada. */
    @Test fun personalRulesComeWithWhatTheyRequire() {
        val contacts = PersonInput("Ana", rules = listOf(PersonRule("parties.data.contacts", Decision.ALLOW)))
        contacts.validateRequirements(profile = setOf("parties.open"))
        val message = "Marque Consultar em Parceiros para Documentos e contatos"
        assertEquals(message, refusal { contacts.validateRequirements(profile = emptySet()) })
        contacts.validateRequirements(profile = emptySet(), before = grants(contacts.rules, emptySet()))
        PersonInput("Ana", administrator = true, rules = contacts.rules).validateRequirements(profile = emptySet())
    }

    @Test fun personCreationReplaysOnlyTheSameUntouchedRecord() {
        val saved = person(email = "ana@x.example").copy(rules = listOf(open, write), profileId = uuid(3))
        fun replays(
            name: String = " Ana ",
            login: String = " ana ",
            administrator: Boolean = false,
            rules: List<PersonRule> = listOf(write, open),
            profile: UUID? = uuid(3),
            email: String? = " ana@x.example",
            person: AdminPerson = saved,
        ) = person.replays(PersonInput(name, login, administrator, rules, profileId = profile, email = email))
        assertTrue(replays())
        assertFalse(replays(person = saved.copy(revision = 2)))
        assertFalse(replays(name = "Bia"))
        assertFalse(replays(login = "bia"))
        assertFalse(replays(administrator = true))
        assertFalse(replays(rules = listOf(open)))
        assertFalse(replays(profile = null))
        assertFalse(replays(email = null))
        assertTrue(replays(email = null, person = saved.copy(email = "")))
    }

    /** O histórico grava só o que mudou no cadastro, com o `%` e o `;` do texto codificados. */
    @Test fun anEditRecordsWhatChangedInThePersonRecord() {
        val prior = person("Júlia", "julia")
        val promoted = PersonInput("Júlia", "julia.costa", true, profileId = uuid(4), email = "julia.costa@x.example")
        assertEquals(
            "login=julia → julia.costa;email= → julia.costa@x.example;profile=- → ${uuid(4)};administrator=false → true",
            personChanges(prior, promoted),
        )
        assertEquals("name=Júlia → Júlia %3B Costa 100%25", personChanges(prior, PersonInput(" Júlia ; Costa 100% ", email = "")))
        assertEquals("profile=${uuid(4)} → -", personChanges(prior.copy(profileId = uuid(4)), PersonInput("Júlia")))
        // Login em branco e e-mail nulo mantêm os atuais: o cadastro não mudou.
        assertEquals("", personChanges(prior.copy(email = "j@x.example"), PersonInput("Júlia", "")))
    }

    @Test fun profilesNeedANameAndAtLeastOneAccess() {
        ProfileInput(" Líder ", " ", setOf("parties.open")).validate()
        ProfileInput("L", "d".repeat(255), setOf("parties.open")).validate()
        ProfileInput("L".repeat(128), rights = setOf("parties.open")).validate()
        val bounds = "Nome ou descrição inválida"
        for (blank in listOf(" ", "\u200B")) {
            assertEquals(bounds, refusal { ProfileInput(blank, rights = setOf("parties.open")).validate() })
        }
        assertEquals(bounds, refusal { ProfileInput("N".repeat(129), rights = setOf("parties.open")).validate() })
        assertEquals(bounds, refusal { ProfileInput("Líder", "d".repeat(256), setOf("parties.open")).validate() })
        assertEquals("Marque ao menos um acesso", refusal { ProfileInput("Vazio").validate() })
        assertEquals("Permissão inválida", refusal { ProfileInput("Líder", rights = setOf("admin.open")).validate() })
        assertEquals(
            "Marque Consultar em Parceiros para Documentos e contatos",
            refusal { ProfileInput("Líder", rights = setOf("parties.data.contacts")).validate() },
        )
    }

    @Test fun profileCreationReplaysOnlyAnUntouchedCopyAndItsRightsAreRules() {
        val saved = AdminProfile(uuid(1), "Líder", "Escritório", setOf("parties.open"), 1)
        val input = ProfileInput(" Líder ", " Escritório ", setOf("parties.open"))
        assertTrue(saved.replays(input))
        assertFalse(saved.copy(revision = 2).replays(input))
        assertFalse(saved.replays(input.copy(name = "Outro")))
        assertFalse(saved.replays(input.copy(description = "Filial")))
        assertFalse(saved.replays(input.copy(rights = emptySet())))
        assertEquals(listOf(open), saved.rules())
        assertEquals(listOf(open), input.rules())
    }

    /** O nome do perfil é único na empresa, sem contar caixa, acento nem espaço nas pontas. */
    @Test fun aProfileNameIsFreeOnlyForTheProfileThatHoldsIt() {
        val profiles = listOf(AdminProfile(uuid(1), "Líder", "", emptySet(), 1))
        ProfileInput(" líder ").requireFreeName(uuid(1), profiles)
        ProfileInput("Líder").requireFreeName(uuid(2), emptyList())
        ProfileInput("Líder 2").requireFreeName(uuid(2), profiles)
        for (same in listOf("Lider", " LÍDER ", "Líder")) {
            assertEquals("Já existe um perfil com esse nome", conflict { ProfileInput(same).requireFreeName(uuid(2), profiles) })
        }
    }

    @Test fun staleRevisionsAreConflicts() {
        val message = "O cadastro foi alterado. Atualize a página."
        requireRevision(3, 3)
        assertEquals(message, conflict { requireRevision(3, 2) })
        assertEquals(message, conflict { requireRevision(3, null) })
        assertEquals(message, conflict { staleRecord() })
    }

    /** A criação repetida devolve o cadastro gravado; o id em uso com outro conteúdo, onde for, recusa. */
    @Test fun aCreationReplaysTheSavedRecordAndRefusesAnIdTakenElsewhere() {
        val message = "O cadastro foi alterado. Atualize a página."
        assertEquals("gravada", replayedCreation("gravada", taken = true) { it == "gravada" })
        assertNull(replayedCreation<String>(null, taken = false) { true })
        assertEquals(message, conflict { replayedCreation("gravada", taken = true) { false } })
        assertEquals(message, conflict { replayedCreation<String>(null, taken = true) { true } })
    }
}

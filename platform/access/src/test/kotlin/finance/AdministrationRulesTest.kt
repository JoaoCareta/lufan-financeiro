package finance

import finance.access.adapters.web.EditedPerson
import finance.access.adapters.web.NewPerson
import finance.access.domain.AdminPerson
import finance.access.domain.AdminProfile
import finance.access.domain.Authority
import finance.access.domain.Decision
import finance.access.domain.PersonRecord
import finance.access.domain.PersonRule
import finance.access.domain.grants
import finance.access.domain.personId
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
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
        val input = personInput(" Ana ", " ana ", temporaryPassword = password, email = " ana@x.example ")
        assertEquals(listOf(" Ana ", " ana ", password, " ana@x.example "), with(input) { listOf(name, login, temporaryPassword, email) })
        assertEquals(listOf("Ana", "ana", "ana@x.example"), with(input) { listOf(trimmedName, trimmedLogin, trimmedEmail) })
        assertEquals("ana@x.example", personInput("Ana", "ana", email = "\u200Bana@x\u200B.example ").trimmedEmail)
        val bodies =
            listOf(
                NewPerson(null, "Ana", "ana", password, profileId = null),
                EditedPerson("Ana", "ana", "", password, false, null, emptyList(), 1),
            )
        for (holder in bodies + input) assertFalse(password in holder.toString())
        val pasted = profileInput("Lí\u200Bder \u200B", "\u200BEscritório")
        assertEquals("Líder" to "Escritório", pasted.trimmedName to pasted.trimmedDescription)
    }

    @Test fun personNameLoginAndPasswordHaveBounds() {
        personInput(" Ana ", " ana ").validate()
        personInput("A".repeat(128), "l".repeat(64), temporaryPassword = password).validate()
        personInput("Ana", "ana", temporaryPassword = "x".repeat(128)).validate()
        personInput("A", "a.b_c-1").validate()
        assertEquals("Ana", personInput("A​na", "ana").trimmedName)
        for (name in listOf("   ", "​", "A".repeat(129))) assertEquals("Nome inválido", refusal { personInput(name, "ana").validate() })
        for (login in listOf("l".repeat(65), "", " ", "ab", "Ana", "a​dmin", "ana silva", "ana\u0007")) {
            assertEquals(
                "Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado",
                refusal { personInput("Ana", login).validate() },
            )
        }
        for (length in listOf(11, 129)) {
            assertEquals(
                "Use de 12 a 128 caracteres na senha temporária",
                refusal { personInput("Ana", "ana", temporaryPassword = "x".repeat(length)).validate() },
            )
        }
        assertEquals("Regra repetida", refusal { personInput("Ana", "ana", rules = listOf(open, open)).validate() })
    }

    @Test fun emailIsOptionalButMustLookLikeAnAddress() {
        for (email in listOf("", "  ", " ana@empresa.example ", "a@b.co", "a".repeat(242) + "@empresa.com")) {
            personInput("Ana", "ana", email = email).validate()
        }
        val wrong = listOf("ana", "ana@", "@empresa.example", "ana@empresa", "ana silva@empresa.example", "a".repeat(243) + "@empresa.com")
        for (email in wrong) assertEquals("E-mail inválido", refusal { personInput("Ana", "ana", email = email).validate() }, email)
    }

    /** O diretório recusa a senha igual ao login sem dizer o motivo: a regra nasce aqui, no cadastro e na edição. */
    @Test fun theTemporaryPasswordDiffersFromTheLogin() {
        val message = "Use uma senha temporária diferente do login"
        val login = "ana.oliveira.1"
        for (same in listOf(login, login.uppercase())) {
            assertEquals(message, refusal { personInput("Ana", login, temporaryPassword = same).validate() })
        }
        personInput("Ana", login, temporaryPassword = "ana.oliveira.12").validate()
    }

    @Test fun aNewPersonNeedsAPassword() {
        personInput("Ana", "ana", temporaryPassword = password).requirePassword()
        val message = "Informe uma senha temporária entre 12 e 128 caracteres"
        assertEquals(message, refusal { personInput("Ana", "ana").requirePassword() })
    }

    /** As regras da pessoa valem junto com o perfil escolhido; o administrador alcança tudo, e as dele não pedem nada. */
    @Test fun personalRulesComeWithWhatTheyRequire() {
        val contacts = personInput("Ana", "ana", rules = listOf(PersonRule("parties.data.contacts", Decision.ALLOW)))
        contacts.validateRequirements(profile = setOf("parties.open"))
        val message = "Marque Consultar em Parceiros para Documentos e contatos"
        assertEquals(message, refusal { contacts.validateRequirements(profile = emptySet()) })
        contacts.validateRequirements(profile = emptySet(), before = grants(contacts.rules, emptySet()))
        personInput("Ana", "ana", administrator = true, rules = contacts.rules).validateRequirements(profile = emptySet())
    }

    @Test fun personCreationReplaysOnlyTheSameUntouchedRecord() {
        val saved = person(email = "ana@x.example").copy(rules = listOf(open, write), profileId = uuid(3))
        fun replays(
            name: String = " Ana ",
            login: String = " ana ",
            administrator: Boolean = false,
            rules: List<PersonRule> = listOf(write, open),
            profile: UUID? = uuid(3),
            email: String = " ana@x.example",
            person: AdminPerson = saved,
        ) = person.replays(personInput(name, login, administrator, rules, profileId = profile, email = email))
        assertTrue(replays())
        assertFalse(replays(person = saved.copy(revision = 2)))
        assertFalse(replays(name = "Bia"))
        assertFalse(replays(login = "bia"))
        assertFalse(replays(administrator = true))
        assertFalse(replays(rules = listOf(open)))
        assertFalse(replays(profile = null))
        assertFalse(replays(email = ""))
        assertTrue(replays(email = "", person = saved.copy(email = "")))
    }

    /** A senha não se compara: confirmar a edição que a traz diria que vale uma que talvez outra pessoa já tenha trocado. */
    @Test fun aPersonEditReplaysOnlyWhatTheRecordHoldsAndNeverAPassword() {
        val saved = person().copy(revision = 4)
        assertTrue(saved.replaysEdit(personInput(" Ana ", "ana")))
        assertFalse(saved.replaysEdit(personInput("Bia", "ana")))
        assertFalse(saved.replaysEdit(personInput("Ana", "ana", temporaryPassword = password)))
    }

    @Test fun profilesNeedANameAndAtLeastOneAccess() {
        profileInput(" Líder ", " ", setOf("parties.open")).validate()
        profileInput("L", "d".repeat(255), setOf("parties.open")).validate()
        profileInput("L".repeat(128), rights = setOf("parties.open")).validate()
        val bounds = "Nome ou descrição inválida"
        for (blank in listOf(" ", "\u200B")) {
            assertEquals(bounds, refusal { profileInput(blank, rights = setOf("parties.open")).validate() })
        }
        assertEquals(bounds, refusal { profileInput("N".repeat(129), rights = setOf("parties.open")).validate() })
        assertEquals(bounds, refusal { profileInput("Líder", "d".repeat(256), setOf("parties.open")).validate() })
        assertEquals("Marque ao menos um acesso", refusal { profileInput("Vazio").validate() })
        assertEquals("Permissão inválida", refusal { profileInput("Líder", rights = setOf("admin.open")).validate() })
        assertEquals(
            "Marque Consultar em Parceiros para Documentos e contatos",
            refusal { profileInput("Líder", rights = setOf("parties.data.contacts")).validate() },
        )
    }

    @Test fun profileCreationReplaysOnlyAnUntouchedCopyAndItsRightsAreRules() {
        val saved = AdminProfile(uuid(1), "Líder", "Escritório", setOf("parties.open"), 1)
        val input = profileInput(" Líder ", " Escritório ", setOf("parties.open"))
        assertTrue(saved.replays(input))
        assertFalse(saved.copy(revision = 2).replays(input))
        assertFalse(saved.replays(input.copy(name = "Outro")))
        assertFalse(saved.replays(input.copy(description = "Filial")))
        assertFalse(saved.replays(input.copy(rights = emptySet())))
        assertTrue(saved.copy(revision = 2).replaysEdit(input))
        assertFalse(saved.replaysEdit(input.copy(name = "Outro")))
        assertEquals(listOf(open), saved.rules())
        assertEquals(listOf(open), input.rules())
    }

    /** O nome do perfil é único na empresa, sem contar caixa, acento nem espaço nas pontas. */
    @Test fun aProfileNameIsFreeOnlyForTheProfileThatHoldsIt() {
        val profiles = listOf(AdminProfile(uuid(1), "Líder", "", emptySet(), 1))
        profileInput(" líder ").requireFreeName(uuid(1), profiles)
        profileInput("Líder").requireFreeName(uuid(2), emptyList())
        profileInput("Líder 2").requireFreeName(uuid(2), profiles)
        for (same in listOf("Lider", " LÍDER ", "Líder")) {
            assertEquals("Já existe um perfil com esse nome", conflict { profileInput(same).requireFreeName(uuid(2), profiles) })
        }
    }

    /** A pessoa mostrada na administração junta o cadastro ao que a autoridade dela alcança. */
    @Test fun aPersonIsTheRecordWithTheAccessSheHas() {
        val record = PersonRecord(uuid(1), "Ana", "ana", "ana@x.example", uuid(3), 4)
        val access = Authority(uuid(1), GroupId("grupo"), administrator = false, personal = listOf(open), profile = emptySet())
        assertEquals(
            AdminPerson(uuid(1), "Ana", "ana", false, 4, listOf(open), access.summary(), uuid(3), "ana@x.example"),
            record.withAccess(access),
        )
        assertTrue(record.withAccess(access.copy(administrator = true)).administrator)
    }
}

package finance

import finance.access.domain.AccessChange
import finance.access.domain.AdminPerson
import finance.access.domain.AdminProfile
import finance.access.domain.AuditAction
import finance.access.domain.AuditEntry
import finance.access.domain.AuditPage
import finance.access.domain.Decision
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.access.domain.ProfileInput
import finance.access.domain.identityHistory
import finance.access.domain.personHistory
import finance.access.domain.profileHistory
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

/** O que cada gravação da administração deixa no histórico, e como ele é lido em páginas. */
@Tag("unit")
class AccessHistoryTest {
    private val open = PersonRule("parties.open", Decision.ALLOW)
    private val write = PersonRule("parties.write", Decision.DENY)
    private val created = AccessChange(AuditAction.ACCOUNT_CREATE)

    private fun uuid(n: Int) = UUID.fromString("00000000-0000-0000-0000-%012d".format(n))

    private fun person(name: String = "Júlia", login: String = "julia") =
        AdminPerson(uuid(1), name, login, false, 1, emptyList(), emptyList())

    /** A linha da operação, a última: o que mudou no cadastro. */
    private fun edit(prior: AdminPerson, input: PersonInput) = personHistory(prior, input).last().also {
        assertEquals(AuditAction.ACCOUNT_UPDATE, it.action)
    }.detail

    @Test fun eachLineNamesWhereItHappenedAndAlwaysHasAReason() {
        val company = CompanyId("matriz")
        assertEquals("matriz/${uuid(1)}", created.target(company, uuid(1)))
        assertEquals("Administração de acessos", created.reason)
        val rule = AccessChange(AuditAction.ACCESS_RULE, "allow → deny", "parties.open")
        assertEquals("matriz/${uuid(1)}/parties.open", rule.target(company, uuid(1)))
        assertEquals("allow → deny", rule.reason)
    }

    @Test fun aNewPersonRecordsTheAccessSheStartsWith() {
        assertEquals(listOf(created), personHistory(null, PersonInput("Ana", "ana", temporaryPassword = "x".repeat(12))))
        assertEquals(
            listOf(
                AccessChange(AuditAction.ACCESS_PROFILE, "- → ${uuid(3)}"),
                AccessChange(AuditAction.ACCESS_RULE, "inherit → allow", "parties.open"),
                AccessChange(AuditAction.ADMIN_GRANT),
                created,
            ),
            personHistory(null, PersonInput("Ana", "ana", administrator = true, rules = listOf(open), profileId = uuid(3))),
        )
    }

    @Test fun anEditRecordsThePasswordTheProfileTheRulesAndTheRole() {
        val prior = person("Ana", "ana").copy(administrator = true, rules = listOf(open, write), profileId = uuid(3))
        assertEquals(
            listOf(
                AccessChange(AuditAction.ACCOUNT_PASSWORD_RESET),
                AccessChange(AuditAction.ACCESS_PROFILE, "${uuid(3)} → -"),
                AccessChange(AuditAction.ACCESS_RULE, "deny → inherit", "parties.write"),
                AccessChange(AuditAction.ADMIN_REVOKE),
                AccessChange(AuditAction.ACCOUNT_UPDATE, "profile=${uuid(3)} → -;administrator=true → false"),
            ),
            personHistory(prior, PersonInput("Ana", "ana", rules = listOf(open), temporaryPassword = "x".repeat(12))),
        )
        assertEquals(listOf(AccessChange(AuditAction.ACCOUNT_UPDATE)), personHistory(person("Ana", "ana"), PersonInput("Ana", "ana")))
    }

    /** O histórico grava só o que mudou no cadastro, com o `%` e o `;` do texto codificados. */
    @Test fun anEditRecordsWhatChangedInThePersonRecord() {
        val prior = person()
        val promoted = PersonInput("Júlia", "julia.costa", true, profileId = uuid(4), email = "julia.costa@x.example")
        assertEquals(
            "login=julia → julia.costa;email= → julia.costa@x.example;profile=- → ${uuid(4)};administrator=false → true",
            edit(prior, promoted),
        )
        assertEquals("name=Júlia → Júlia %3B Costa 100%25", edit(prior, PersonInput(" Júlia ; Costa 100% ", "julia")))
        assertEquals("profile=${uuid(4)} → -", edit(prior.copy(profileId = uuid(4)), PersonInput("Júlia", "julia")))
        assertEquals("email=j@x.example → ", edit(prior.copy(email = "j@x.example"), PersonInput("Júlia", "julia")))
        assertEquals("", edit(prior, PersonInput("Júlia", "julia")))
    }

    /** As outras empresas da pessoa gravam só o que é da conta: o perfil, as regras e o papel são de uma empresa. */
    @Test fun theOtherCompaniesRecordOnlyWhatBelongsToTheAccount() {
        val access = PersonInput("Júlia", "julia", administrator = true, profileId = uuid(4), rules = listOf(open))
        assertEquals(emptyList<AccessChange>(), identityHistory(person(), access))
        val reset = AccessChange(AuditAction.ACCOUNT_PASSWORD_RESET)
        assertEquals(listOf(reset), identityHistory(person(), PersonInput("Júlia", "julia", temporaryPassword = "x".repeat(12))))
        val renamed = AccessChange(AuditAction.ACCOUNT_UPDATE, "name=Júlia → Ana;login=julia → ana;email= → ana@x.example")
        val everything = PersonInput("Ana", "ana", true, profileId = uuid(4), temporaryPassword = "x".repeat(12), email = "ana@x.example")
        assertEquals(listOf(reset, renamed), identityHistory(person(), everything))
    }

    @Test fun aProfileRecordsEachRightThatChanges() {
        val input = ProfileInput("Consulta", rights = setOf("parties.open"))
        assertEquals(
            listOf(AccessChange(AuditAction.ACCESS_RULE, "inherit → allow", "parties.open"), AccessChange(AuditAction.PROFILE_CREATE)),
            profileHistory(null, input),
        )
        val prior = AdminProfile(uuid(2), "Consulta", "", setOf("parties.open", "parties.data.contacts"), 1)
        assertEquals(
            listOf(
                AccessChange(AuditAction.ACCESS_RULE, "allow → inherit", "parties.data.contacts"),
                AccessChange(AuditAction.PROFILE_UPDATE),
            ),
            profileHistory(prior, input),
        )
    }

    /** A leitura pede uma linha a mais que a página: se ela vier, há outra página depois da última linha mostrada. */
    @Test fun aPageEndsWhereTheNextOneStarts() {
        fun rows(count: Int) = List(count) { index ->
            AuditEntry(1000L - index, Instant.EPOCH, null, "account.create", "matriz", "allowed", "", null, 1, null)
        }
        val full = AuditPage.of(rows(AuditPage.ENTRIES + 1))
        assertEquals(AuditPage.ENTRIES, full.entries.size)
        assertEquals(full.entries.last().id, full.next)
        val last = AuditPage.of(rows(AuditPage.ENTRIES))
        assertEquals(AuditPage.ENTRIES, last.entries.size)
        assertNull(last.next)
        assertEquals(AuditPage(emptyList(), null), AuditPage.of(emptyList()))
    }
}

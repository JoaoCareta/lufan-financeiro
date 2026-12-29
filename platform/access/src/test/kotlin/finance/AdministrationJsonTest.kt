package finance

import finance.access.domain.AdminPerson
import finance.access.domain.AdminProfile
import finance.access.domain.AuditAction
import finance.access.domain.AuditEntry
import finance.access.domain.AuditPage
import finance.access.domain.Authority
import finance.access.domain.CompanyEntry
import finance.access.domain.Decision
import finance.access.domain.DirectoryView
import finance.access.domain.EffectiveModule
import finance.access.domain.PeopleSource
import finance.access.domain.PermissionCatalog
import finance.access.domain.PersonEntry
import finance.access.domain.PersonRule
import finance.access.domain.WorkContext
import finance.access.domain.citedIds
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Shown
import finance.shared.web.ValueJson
import finance.shared.web.keyedEnums
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import java.time.Instant
import java.util.UUID

/** A forma em que o contexto de trabalho e a administração trafegam. */
@Tag("unit")
class AdministrationJsonTest {
    private val json = JsonMapper.builder().addModule(KotlinModule.Builder().build()).addModule(ValueJson().kernelValues())
        .keyedEnums().build()
    private val open = PersonRule("parties.open", Decision.ALLOW)
    private val write = PersonRule("parties.write", Decision.DENY)

    private fun uuid(n: Int) = UUID.fromString("00000000-0000-0000-0000-%012d".format(n))

    /** Os dois módulos de títulos são iguais, menos no nome. */
    private fun titles(id: String, name: String) =
        """{"id":"$id","name":"$name","actions":[{"key":"$id.open","label":"Consultar","requires":[]},""" +
            """{"key":"$id.write","label":"Lançar, alterar e cancelar","requires":["$id.open"]},""" +
            """{"key":"$id.settle","label":"Liquidar e estornar","requires":["$id.open"]}],"fields":[]},"""

    @Test fun theWorkContextTravelsWithEachCompanyAndWhatHoldsInIt() {
        val reader = Authority(uuid(1), GroupId("grupo"), administrator = false, personal = listOf(open, write), profile = emptySet())
        val company = CompanyEntry(CompanyId("matriz"), "Matriz", "Grupo", "America/Manaus").openedBy(reader)
        assertEquals(
            """{"accountId":"${uuid(1)}","companies":[{"id":"matriz","name":"Matriz","groupName":"Grupo",""" +
                """"timeZone":"America/Manaus","actions":["parties.open"]}]}""",
            json.writeValueAsString(WorkContext(uuid(1), listOf(company))),
        )
    }

    @Test fun theDirectoryTravelsWithTheCatalogAndTheProfiles() {
        val view = DirectoryView(
            PermissionCatalog.modules,
            listOf(AdminProfile(uuid(3), "Líder", "Escritório", setOf("parties.open"), 2, members = 5)),
            PeopleSource.SHARED,
        )
        assertEquals(
            """{"modules":[{"id":"parties","name":"Parceiros","actions":[""" +
                """{"key":"parties.open","label":"Consultar","requires":[]},""" +
                """{"key":"parties.write","label":"Cadastrar e alterar","requires":["parties.open","parties.data.contacts"]}],""" +
                """"fields":[{"key":"parties.data.contacts","label":"Documentos e contatos","requires":["parties.open"]}]},""" +
                """{"id":"chart","name":"Plano de contas","actions":[{"key":"chart.open","label":"Consultar","requires":[]},""" +
                """{"key":"chart.write","label":"Cadastrar e alterar","requires":["chart.open"]}],"fields":[]},""" +
                """{"id":"treasury","name":"Tesouraria","actions":[""" +
                """{"key":"treasury.open","label":"Consultar","requires":[]},""" +
                """{"key":"treasury.write","label":"Cadastrar e alterar contas",""" +
                """"requires":["treasury.open","treasury.data.balances"]},""" +
                """{"key":"treasury.transfer","label":"Transferir e estornar",""" +
                """"requires":["treasury.open","treasury.data.balances"]}],""" +
                """"fields":[{"key":"treasury.data.balances","label":"Saldos e extrato","requires":["treasury.open"]}]},""" +
                titles("payables", "Contas a pagar") + titles("receivables", "Contas a receber") +
                """{"id":"reports","name":"Gestão","actions":[{"key":"reports.open",""" +
                """"label":"Consultar os relatórios e os totais de contas a pagar e a receber","requires":[]}],"fields":[]},""" +
                """{"id":"admin","name":"Permissões","actions":[{"key":"admin.open","label":"Administrar pessoas","requires":[]}],""" +
                """"fields":[]}],"profiles":[{"id":"${uuid(3)}","name":"Líder","description":"Escritório","rights":["parties.open"],""" +
                """"revision":2,"members":5}],"peopleSource":"shared"}""",
            json.writeValueAsString(view),
        )
    }

    @Test fun peopleTravelWithTheirRoleProfileAndEffectiveAccess() {
        val effective = listOf(
            EffectiveModule("parties", Shown.Granted(listOf("Consultar"))),
            EffectiveModule("admin", Shown.Granted(emptyList())),
        )
        val person = AdminPerson(uuid(4), "Ana", "ana", true, 2, listOf(open), effective, uuid(3), "ana@x.example")
        assertEquals(
            """{"id":"${uuid(4)}","name":"Ana","login":"ana","administrator":true,"revision":2,""" +
                """"rules":[{"key":"parties.open","decision":"allow"}],""" +
                """"effective":[{"moduleId":"parties","access":"Consultar","granted":true},""" +
                """{"moduleId":"admin","access":"Sem acesso","granted":false}],""" +
                """"profileId":"${uuid(3)}","email":"ana@x.example"}""",
            json.writeValueAsString(person),
        )
        assertEquals(
            """{"id":"${uuid(5)}","name":"Bia","login":"bia","administrator":true,"profileId":"${uuid(3)}"}""",
            json.writeValueAsString(PersonEntry(uuid(5), "Bia", "bia", true, uuid(3))),
        )
    }

    @Test fun auditHistoryTravelsWithEveryColumnAndTheNextCursor() {
        val at = Instant.parse("2026-12-03T11:30:00Z")
        val entry = AuditEntry(
            7, at, Shown.Account("Ana", removed = true), AuditAction.ACCOUNT_CREATE.key, "bia", "allowed", "Admissão", "10.0.0.1", 2,
            at.plusSeconds(60),
        )
        assertEquals(
            """{"entries":[{"id":7,"at":"2026-12-03T11:30:00Z","actorName":"Ana (Removido)","action":"account.create",""" +
                """"target":"bia","result":"allowed","reason":"Admissão","ip":"10.0.0.1","occurrences":2,""" +
                """"lastAt":"2026-12-03T11:31:00Z"}],"next":6,"names":{"${uuid(5)}":"Perfil antigo"}}""",
            json.writeValueAsString(AuditPage(listOf(entry), 6, mapOf(uuid(5) to Shown.Plain("Perfil antigo")))),
        )
        // A página leva o nome de quem o alvo ou o motivo citam pelo id, para a tela não mostrar o id.
        val cited = listOf(
            entry.copy(target = "matriz/${uuid(5)}/parties.open", reason = "allow → deny"),
            entry.copy(target = "matriz/${uuid(5)}", reason = "- → ${uuid(6)}"),
        )
        assertEquals(setOf(uuid(5), uuid(6)), citedIds(cited))
        assertEquals(emptySet<UUID>(), citedIds(listOf(entry)))
    }
}

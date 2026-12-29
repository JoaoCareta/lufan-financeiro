package finance

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.application.CompanyCalendar
import finance.access.application.CompanyLocks
import finance.access.application.OperationAuditLog
import finance.access.domain.AccessDenied
import finance.access.domain.Decision
import finance.access.domain.PersonRule
import finance.shared.kernel.Actor
import finance.shared.kernel.Shown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** Quem passa, quem é negado e o que a negativa deixa no histórico; e as leituras que dependem disso. */
@Tag("unit")
class AuthorizationServiceTest {
    private val access = AccessFixture()
    private val service = access.authorization
    private val matriz = access.matriz
    private val filial = access.filial
    private val readerId = UUID(0, 2)
    private val reader = access.person(readerId, "leitor", listOf(matriz)).also {
        access.held[matriz to readerId] = AccessFixture.Policy(false, null, listOf(PersonRule("parties.open", Decision.ALLOW)))
    }
    private val boss = access.person(UUID(0, 1), "chefe", listOf(matriz, filial), administrator = true)
    private val stranger = Actor(access.issuer, "ninguem")

    /** A negativa chega à borda da rota, que a grava. */
    private fun denied(block: () -> Unit) = access.denials.record(assertThrows<AccessDenied>(block))

    @Test fun aGrantCarriesWhoAndWhere() {
        val grant = service.require(reader, Permission.PARTIES_OPEN, matriz)
        assertEquals(CompanyAccess(matriz, access.group, reader), grant)
        assertTrue(service.scope(reader, Permission.PARTIES_OPEN, matriz).granted)
        assertFalse(service.availableScope(reader, Permission.PARTIES_WRITE, matriz).granted)
        assertEquals(access.group, service.requireAdmin(boss, matriz))
        service.requireAdmin(boss, listOf(matriz, filial))
        service.requireWholeRecords(boss, matriz, CompanyModule.PARTIES)
        assertTrue(access.trail.isEmpty())
    }

    @Test fun aDenialNamesTheMissingActionAndRepeatsAreCounted() {
        denied { service.require(reader, listOf(Permission.PARTIES_OPEN, Permission.PARTIES_WRITE), matriz) }
        denied { service.require(reader, Permission.PARTIES_WRITE, matriz) }
        denied { service.scope(reader, Permission.PARTIES_WRITE, matriz) }
        denied { service.requireWholeRecords(reader, matriz, CompanyModule.PARTIES) }
        denied { service.requireAdmin(reader, matriz) }
        val actions = listOf("parties.write", "parties.data.contacts", "admin.open")
        assertEquals(actions.map { "$it matriz denied Sem acesso efetivo" }, access.trail)
    }

    /** Quem insiste não enche o histórico: dentro de um minuto, a mesma negativa soma na mesma linha. */
    @Test fun aRepeatedDenialIsCountedInTheSameLineForAMinute() {
        val attempt = { denied { service.require(reader, Permission.PARTIES_WRITE, matriz) } }
        attempt()
        access.now += Duration.ofMinutes(1)
        attempt()
        assertEquals(1, access.trail.size)
        access.now += Duration.ofMillis(1)
        attempt()
        assertEquals(2, access.trail.size)
    }

    /** Conta desconhecida ou fora da empresa: a negativa é do contexto, e não diz se a empresa existe. */
    @Test fun whoIsOutsideTheCompanyIsDeniedTheContext() {
        denied { service.availableScope(reader, Permission.PARTIES_OPEN, filial) }
        denied { service.require(stranger, Permission.PARTIES_OPEN, matriz) }
        denied { service.requireAdmin(stranger, listOf(filial)) }
        assertEquals(listOf("filial", "matriz", "filial").map { "context.read $it denied Sem acesso efetivo" }, access.trail)
        val manager = access.person(UUID(0, 3), "gerente", listOf(matriz), administrator = true)
        denied { service.requireAdmin(manager, listOf(matriz, filial)) }
        assertEquals("admin.open filial denied Sem acesso efetivo", access.trail.last())
    }

    @Test fun theContextListsTheCompaniesWithWhatHoldsInEach() {
        val context = access.contexts.context(reader)
        assertEquals(readerId, context.accountId)
        assertEquals(listOf(matriz to listOf(Permission.PARTIES_OPEN)), context.companies.map { it.id to it.actions })
        denied { access.contexts.context(stranger) }
        assertEquals(listOf("context.read login denied Sem acesso efetivo"), access.trail)
    }

    @Test fun theAdministrationIsReadOnlyByTheAdministrator() {
        val query = access.query
        val profile = access.profileService.createProfile(boss, matriz, null, profileInput("Consulta", rights = setOf("parties.open")))
        assertEquals(listOf(profile), query.view(boss, matriz).profiles)
        val modules = listOf("parties", "chart", "treasury", "payables", "receivables", "reports", "admin")
        assertEquals(modules, query.view(boss, matriz).modules.map { it.id })
        assertEquals(listOf("Leitor"), query.people(boss, matriz, " Lei ", null).items.map { it.name })
        assertEquals(listOf("Consultar"), query.person(boss, matriz, readerId).effective.first().access.actions)
        denied { query.view(reader, matriz) }
        denied { query.people(reader, matriz, null, null) }
        denied { query.person(reader, matriz, readerId) }
        denied { query.history(reader, matriz, null) }
    }

    /** O histórico vem em páginas e com o nome das pessoas e dos registros que ele cita pelo id, para a tela não mostrar o id. */
    @Test fun theHistoryNamesWhoItCites() {
        access.audit.record(boss, AuditedOperation.PARTY_DEACTIVATE, "matriz/${access.recordId}", "allowed", "Revisão 2")
        access.audit.record(boss, AuditedOperation.PARTY_DEACTIVATE, "matriz/$readerId", "allowed", "${UUID(0, 7)} → -")
        repeat(50) { access.audit.record(boss, AuditedOperation.PARTY_DEACTIVATE, "matriz", "allowed", "outra") }
        val first = access.query.history(boss, matriz, null)
        assertEquals(50 to 3L, first.entries.size to first.next)
        assertTrue(first.names.isEmpty())
        val last = access.query.history(boss, matriz, first.next)
        val names = mapOf(
            readerId to Shown.Account("Leitor", false),
            UUID(0, 7) to Shown.Plain("Perfil antigo"),
            access.recordId to Shown.Plain("Papelaria"),
        )
        assertEquals(names, last.names)
    }

    /** O que os outros contextos usam: a trava, a auditoria da operação e o dia no fuso da empresa. */
    @Test fun thePublishedPortsAnswerForTheCompany() {
        CompanyLocks(access.companies).lock(matriz)
        assertEquals("trava matriz", access.journal.last())
        OperationAuditLog(access.audit).record(boss, AuditedOperation.PARTY_DEACTIVATE, matriz, readerId, "Inativo")
        assertEquals("parties.deactivate matriz/$readerId allowed Inativo", access.trail.last())
        val calendar = CompanyCalendar(access.companies, Clock.fixed(Instant.parse("2026-12-15T02:00:00Z"), ZoneOffset.UTC))
        assertEquals(ZoneId.of("America/Manaus"), calendar.timeZone(matriz))
        assertEquals(LocalDate.of(2026, 12, 14), calendar.today(matriz))
    }
}

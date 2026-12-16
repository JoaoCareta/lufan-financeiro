package finance.access.application

import finance.access.api.AdministrationChanged
import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AccessChange
import finance.access.domain.AdminPerson
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.notFound
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * O que toda escrita da administração faz: travar o grupo antes de ler, exigir o administrador e, no fim, gravar o histórico e
 * publicar o fato. Também monta a pessoa como a tela a mostra.
 */
@Component
class AdministrationGate(
    private val companies: CompanyRepository,
    private val accounts: AccountRepository,
    private val authorities: AuthorityRepository,
    private val authorization: AuthorizationService,
    private val audit: AuditLog,
    private val events: ApplicationEventPublisher,
) {
    fun lockedGroup(actor: Actor, company: CompanyId): GroupId {
        companies.lockGroup(company)
        return authorization.requireAdmin(actor, company)
    }

    fun person(company: CompanyId, id: UUID): AdminPerson = find(company, id) ?: notFound { "Pessoa não encontrada" }

    /** A pessoa na empresa, ou nula quando ela não participa dela. */
    fun find(company: CompanyId, id: UUID): AdminPerson? =
        accounts.person(company, id)?.withAccess(authorities.authorities(id, listOf(company)).getValue(company))

    /**
     * Fecha o comando: grava no histórico de cada empresa as [changes] dela e publica o fato em todas. Fica por último, depois
     * de toda gravação. Uma repetição idempotente devolve antes e não chega aqui: sem mudança, não há histórico nem fato.
     */
    fun done(actor: Actor, id: UUID, changes: Map<CompanyId, List<AccessChange>>) {
        for ((company, lines) in changes) record(actor, company, id, lines)
        for (company in changes.keys) events.publishEvent(AdministrationChanged(company))
    }

    private fun record(actor: Actor, company: CompanyId, id: UUID, lines: List<AccessChange>) {
        for (line in lines) audit.record(actor, line.action, line.target(company, id), AUDIT_ALLOWED, line.reason)
    }
}

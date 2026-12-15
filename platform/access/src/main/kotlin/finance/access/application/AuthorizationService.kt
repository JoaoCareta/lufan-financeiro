package finance.access.application

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.api.RecordScope
import finance.access.domain.AUDIT_DENIED
import finance.access.domain.AuditAction
import finance.access.domain.Authority
import finance.access.domain.DENIAL_WINDOW
import finance.access.domain.SignedAccount
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Registra a negativa em transação própria, para que ela sobreviva ao rollback do comando negado, e devolve a recusa: quem
 * nega faz o `throw` na própria linha.
 */
@Service
class DenialAudit(private val audit: AuditLog) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun refusal(actor: Actor, action: Keyed, target: String): DomainError {
        if (!audit.countDenial(actor, action, target, DENIAL_WINDOW)) {
            audit.record(actor, action, target, AUDIT_DENIED, "Sem acesso efetivo")
        }
        return DomainError.Forbidden()
    }
}

/** Lê a autoridade gravada a cada operação protegida e registra as negativas. Quem não participa da empresa é negado nela. */
@Service
class AuthorizationService(private val authorities: AuthorityRepository, private val denials: DenialAudit) : Authorizer {
    /** As ações que a rota exige; a negativa é da primeira que falta. */
    @Transactional(readOnly = true)
    fun require(actor: Actor, actions: List<Permission>, company: CompanyId): CompanyAccess {
        val account = account(actor, company.value)
        val person = authority(actor, account, company)
        person.denied(actions)?.let { throw denials.refusal(actor, it, company.value) }
        return CompanyAccess(company, person.group, actor, account.name)
    }

    @Transactional(readOnly = true)
    override fun require(actor: Actor, action: Permission, company: CompanyId): CompanyAccess = require(actor, listOf(action), company)

    @Transactional(readOnly = true)
    override fun scope(actor: Actor, action: Permission, company: CompanyId): RecordScope {
        val scope = availableScope(actor, action, company)
        if (!scope.granted) throw denials.refusal(actor, action, company.value)
        return scope
    }

    @Transactional(readOnly = true)
    override fun availableScope(actor: Actor, action: Permission, company: CompanyId): RecordScope =
        authority(actor, account(actor, company.value), company).scope(action)

    @Transactional(readOnly = true)
    fun requireAdmin(actor: Actor, company: CompanyId): GroupId = require(actor, Permission.ADMIN_OPEN, company).group

    /** Exige que [actor] administre cada uma das [companies]; a negativa é da primeira que falta. */
    @Transactional(readOnly = true)
    fun requireAdmin(actor: Actor, companies: List<CompanyId>) {
        val held = authorities.authorities(account(actor, companies.first().value).id, companies)
        companies.find { held[it]?.administrator != true }?.let { throw denials.refusal(actor, Permission.ADMIN_OPEN, it.value) }
    }

    /** A rota de empresa que devolve registros completos, do [module] do controller: ver [Authority.wholeRecordsDenial]. */
    @Transactional(readOnly = true)
    fun requireWholeRecords(actor: Actor, company: CompanyId, module: CompanyModule?) {
        val person = authority(actor, account(actor, company.value), company)
        person.wholeRecordsDenial(module)?.let { throw denials.refusal(actor, it, company.value) }
    }

    private fun account(actor: Actor, target: String): SignedAccount =
        authorities.account(actor) ?: throw denials.refusal(actor, AuditAction.CONTEXT_READ, target)

    private fun authority(actor: Actor, account: SignedAccount, company: CompanyId): Authority =
        authorities.authorities(account.id, listOf(company))[company]
            ?: throw denials.refusal(actor, AuditAction.CONTEXT_READ, company.value)
}

package finance.access.application

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.api.RecordScope
import finance.access.domain.AUDIT_DENIED
import finance.access.domain.AccessDenied
import finance.access.domain.AuditAction
import finance.access.domain.Authority
import finance.access.domain.DENIAL_WINDOW
import finance.access.domain.SignedAccount
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional

/**
 * Grava a negativa no histórico, ou a soma à última igual. Roda numa transação só dela, depois que a do comando negado
 * terminou: quem nega lança [AccessDenied] e não grava nada.
 */
@Service
class DenialAudit(private val audit: AuditLog) {
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun record(denial: AccessDenied) {
        if (audit.countDenial(denial.actor, denial.action, denial.target, DENIAL_WINDOW)) return
        audit.record(denial.actor, denial.action, denial.target, AUDIT_DENIED, "Sem acesso efetivo")
    }
}

/** Lê a autoridade gravada a cada operação protegida. Quem não participa da empresa é negado nela. */
@Service
class AuthorizationService(private val authorities: AuthorityRepository) : Authorizer {
    /** As ações que a rota exige; a negativa é da primeira que falta. */
    @Transactional(readOnly = true)
    fun require(actor: Actor, actions: List<Permission>, company: CompanyId): CompanyAccess {
        val account = account(actor, company.value)
        val person = authority(actor, account, company)
        person.denied(actions)?.let { throw AccessDenied(actor, it, company.value) }
        return CompanyAccess(company, person.group, actor, account.name)
    }

    @Transactional(readOnly = true)
    override fun require(actor: Actor, action: Permission, company: CompanyId): CompanyAccess = require(actor, listOf(action), company)

    @Transactional(readOnly = true)
    override fun scope(actor: Actor, action: Permission, company: CompanyId): RecordScope {
        val scope = availableScope(actor, action, company)
        if (!scope.granted) throw AccessDenied(actor, action, company.value)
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
        companies.find { held[it]?.administrator != true }?.let { throw AccessDenied(actor, Permission.ADMIN_OPEN, it.value) }
    }

    /** A rota de empresa que devolve registros completos, do [module] do controller: ver [Authority.wholeRecordsDenial]. */
    @Transactional(readOnly = true)
    fun requireWholeRecords(actor: Actor, company: CompanyId, module: CompanyModule?) {
        val person = authority(actor, account(actor, company.value), company)
        person.wholeRecordsDenial(module)?.let { throw AccessDenied(actor, it, company.value) }
    }

    private fun account(actor: Actor, target: String): SignedAccount =
        authorities.account(actor) ?: throw AccessDenied(actor, AuditAction.CONTEXT_READ, target)

    private fun authority(actor: Actor, account: SignedAccount, company: CompanyId): Authority =
        authorities.authorities(account.id, listOf(company))[company]
            ?: throw AccessDenied(actor, AuditAction.CONTEXT_READ, company.value)
}

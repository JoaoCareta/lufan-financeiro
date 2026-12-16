package finance.access.application

import finance.access.domain.AccessDenied
import finance.access.domain.AuditAction
import finance.access.domain.WorkContext
import finance.shared.kernel.Actor
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional

/** As empresas da conta autenticada e o que vale em cada uma: a tela monta o menu e os botões com elas. */
@Service
class WorkContextQuery(private val authorities: AuthorityRepository) {
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun context(actor: Actor): WorkContext {
        val account = authorities.account(actor) ?: throw AccessDenied(actor, AuditAction.CONTEXT_READ, "login")
        val companies = authorities.companies(account.id)
        val held = authorities.authorities(account.id, companies.map { it.id })
        return WorkContext(account.id, companies.map { it.openedBy(held.getValue(it.id)) })
    }
}

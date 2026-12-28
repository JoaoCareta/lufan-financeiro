package finance.chart.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.chart.api.ChartAccountId
import finance.chart.api.ChartChanged
import finance.chart.api.Nature
import finance.chart.domain.AccountDetails
import finance.chart.domain.AccountEdit
import finance.chart.domain.ChartName
import finance.chart.domain.GroupEdit
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Cadastro e edição de grupos e contas, com a permissão já conferida na concessão ([CompanyAccess]). Cada comando trava a empresa
 * antes de ler a árvore: os nomes, os códigos e a revisão são conferidos sem ninguém gravando ao lado. O reenvio devolve o que o
 * primeiro envio gravou, e das edições só a inativação entra no histórico, como nos parceiros.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class ChartCommands(
    private val companies: CompanyLock,
    private val charts: ChartRepository,
    private val audit: OperationAudit,
    private val events: ApplicationEventPublisher,
) {
    fun registerGroup(access: CompanyAccess, request: UUID, nature: Nature, name: ChartName): ChartGroupView {
        val company = access.company
        companies.lock(company)
        replayedCreation(charts.groupCreatedBy(company, request)) { it.replays(nature, name) }?.let { return ChartGroupView.of(it) }
        val group = charts.chart(company).registerGroup(UUID.randomUUID(), nature, name)
        charts.create(company, group, request)
        events.publishEvent(ChartChanged(company))
        return ChartGroupView.of(group)
    }

    fun editGroup(access: CompanyAccess, id: UUID, edit: GroupEdit): ChartGroupView {
        val company = access.company
        companies.lock(company)
        val chart = charts.chart(company)
        val prior = chart.groups.find { it.id == id } ?: notFound { "Grupo não encontrado" }
        replayedEdit(prior, prior.revision, edit.revision) { it.replays(edit) }?.let { return ChartGroupView.of(it) }
        val group = chart.changeGroup(prior, edit)
        charts.update(company, group)
        record(access, AuditedOperation.CHART_GROUP_DEACTIVATE, id, group.revision.takeIf { prior.deactivatedBy(group) })
        events.publishEvent(ChartChanged(company))
        return ChartGroupView.of(group)
    }

    fun registerAccount(access: CompanyAccess, request: UUID, details: AccountDetails): ChartAccountView {
        val company = access.company
        companies.lock(company)
        replayedCreation(charts.accountCreatedBy(company, request)) { it.replays(details) }?.let { return ChartAccountView.of(it) }
        val account = charts.chart(company).registerAccount(ChartAccountId(UUID.randomUUID()), details)
        charts.create(company, account, request)
        events.publishEvent(ChartChanged(company))
        return ChartAccountView.of(account)
    }

    fun editAccount(access: CompanyAccess, id: ChartAccountId, edit: AccountEdit): ChartAccountView {
        val company = access.company
        companies.lock(company)
        val chart = charts.chart(company)
        val prior = chart.accounts.find { it.id == id } ?: notFound { "Conta não encontrada" }
        replayedEdit(prior, prior.revision, edit.revision) { it.replays(edit) }?.let { return ChartAccountView.of(it) }
        val account = chart.changeAccount(prior, edit)
        charts.update(company, account)
        record(access, AuditedOperation.CHART_ACCOUNT_DEACTIVATE, id.value, account.revision.takeIf { prior.deactivatedBy(account) })
        events.publishEvent(ChartChanged(company))
        return ChartAccountView.of(account)
    }

    /** A [revision] é a que tirou o registro de uso; nula, a edição não o tirou, e nada entra no histórico. */
    private fun record(access: CompanyAccess, operation: AuditedOperation, id: UUID, revision: Int?) {
        if (revision != null) audit.record(access.actor, operation, access.company, id, "Revisão $revision")
    }
}

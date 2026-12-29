package finance.treasury.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.access.api.changedFields
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.TreasuryChanged
import finance.treasury.domain.AccountDetails
import finance.treasury.domain.AccountEdit
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Opening
import finance.treasury.domain.Position
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

/**
 * Cadastro e edição das contas financeiras, com a permissão já conferida na concessão ([CompanyAccess]). Cada comando trava a empresa
 * antes de ler: o nome, a revisão e o saldo são conferidos sem ninguém gravando ao lado. O saldo inicial chega como função do dia
 * corrente, porque a data dele vai só até hoje.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class AccountCommands(
    private val companies: CompanyLock,
    private val calendar: CompanyDirectory,
    private val accounts: AccountRepository,
    private val cash: CashRepository,
    private val audit: OperationAudit,
    private val events: ApplicationEventPublisher,
) {
    fun register(access: CompanyAccess, request: UUID, details: AccountDetails, opening: (LocalDate) -> Opening): FinancialAccountView {
        val company = access.company
        companies.lock(company)
        val opened = opening(calendar.today(company))
        replayedCreation(accounts.createdBy(company, request)) { it.replays(details, opened) }
            ?.let { return view(it, movements(company, it.id)) }
        val account = FinancialAccount.register(FinancialAccountId(UUID.randomUUID()), details, opened)
        account.requireOwnName(accounts.all(company))
        accounts.create(company, account, request)
        events.publishEvent(TreasuryChanged(company))
        return view(account, Money.ZERO)
    }

    fun edit(access: CompanyAccess, id: FinancialAccountId, edit: (LocalDate) -> AccountEdit): FinancialAccountView {
        val company = access.company
        companies.lock(company)
        val all = accounts.all(company)
        val prior = all.own(id)
        val asked = edit(calendar.today(company))
        val movements = movements(company, id)
        replayedEdit(prior, prior.revision, asked.revision) { it.replays(asked) }?.let { return view(it, movements) }
        val account = prior.change(asked, prior.balance(movements), cash.firstMovement(company, id))
        account.requireOwnName(all)
        accounts.update(company, account)
        record(access, prior, account)
        events.publishEvent(TreasuryChanged(company))
        return view(account, movements)
    }

    /**
     * A mudança do saldo inicial muda todo saldo da conta: o histórico guarda o de antes e o novo, porque a edição grava por cima. A
     * inativação entra como a de um parceiro. A edição que faz as duas coisas deixa uma linha de cada.
     */
    private fun record(access: CompanyAccess, prior: FinancialAccount, account: FinancialAccount) {
        val (actor, company, id) = Triple(access.actor, access.company, account.id.value)
        if (account.openingChanged(prior)) {
            audit.record(actor, AuditedOperation.TREASURY_OPENING_CHANGE, company, id, openingChange(prior.opening, account.opening))
        }
        if (prior.deactivatedBy(account)) {
            audit.record(actor, AuditedOperation.TREASURY_ACCOUNT_DEACTIVATE, company, id, "Revisão ${account.revision}")
        }
    }

    private fun openingChange(before: Opening, after: Opening) =
        changedFields(listOf(Triple("opening", before.amount, after.amount), Triple("openedOn", before.date, after.date)))

    private fun movements(company: CompanyId, id: FinancialAccountId) = cash.sum(company, id, Position.LAST)

    private fun List<FinancialAccount>.own(id: FinancialAccountId) = find { it.id == id } ?: notFound { ACCOUNT_MISSING }

    /** Quem grava vê a conta inteira: a permissão de escrever exige a dos saldos. */
    private fun view(account: FinancialAccount, movements: Money) = FinancialAccountView.of(account, account.balance(movements))
}

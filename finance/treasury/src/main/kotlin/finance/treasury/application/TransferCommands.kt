package finance.treasury.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.MovementId
import finance.treasury.api.TreasuryChanged
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Transfer
import finance.treasury.domain.TransferDraft
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

/**
 * Transferência entre contas e o estorno dela, com a permissão já conferida na concessão ([CompanyAccess]). Cada comando trava a
 * empresa antes de ler, e o reenvio devolve o que o primeiro envio gravou, sem mover o dinheiro de novo.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class TransferCommands(
    private val companies: CompanyLock,
    private val calendar: CompanyDirectory,
    private val accounts: AccountRepository,
    private val cash: CashRepository,
    private val audit: OperationAudit,
    private val events: ApplicationEventPublisher,
) {
    fun transfer(access: CompanyAccess, request: UUID, draft: TransferDraft): TransferView {
        val company = access.company
        companies.lock(company)
        replayedCreation(cash.transferredBy(company, request)) { it.replays(draft) }?.let { return TransferView.of(it) }
        val from = chosen(company, draft.from)
        val to = chosen(company, draft.to)
        val transfer = Transfer.register(UUID.randomUUID(), draft, from, to, calendar.today(company))
        cash.create(company, transfer, request)
        cash.create(company, transfer.movements(newMovement(), newMovement()))
        return done(access, AuditedOperation.TREASURY_TRANSFER_CREATE, transfer, transfer.id)
    }

    fun reverse(access: CompanyAccess, id: UUID, request: UUID, date: LocalDate): TransferView {
        val company = access.company
        companies.lock(company)
        val original = cash.transfer(company, id) ?: notFound { "Transferência não encontrada" }
        replayedCreation(cash.transferredBy(company, request)) { it.replays(original, date) }?.let { return TransferView.of(it) }
        val today = calendar.today(company)
        val reversal = original.reverse(UUID.randomUUID(), date, today, cash.reversed(company, id))
        cash.create(company, reversal, request)
        cash.create(company, reversal.undo(cash.movementsOf(company, id), today, ::newMovement))
        return done(access, AuditedOperation.TREASURY_TRANSFER_REVERSE, reversal, id)
    }

    /** O histórico aponta para a transferência que a pessoa viu ([target]): no estorno, a estornada. */
    private fun done(access: CompanyAccess, operation: AuditedOperation, transfer: Transfer, target: UUID): TransferView {
        audit.record(access.actor, operation, access.company, target, "Data ${transfer.draft.date}")
        events.publishEvent(TreasuryChanged(access.company))
        return TransferView.of(transfer)
    }

    private fun chosen(company: CompanyId, id: FinancialAccountId) = FinancialAccount.chosen(accounts.find(company, id))

    private fun newMovement() = MovementId(UUID.randomUUID())
}

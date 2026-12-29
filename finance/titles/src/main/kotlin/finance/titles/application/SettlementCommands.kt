package finance.titles.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.Settlement
import finance.titles.domain.SettlementDraft
import finance.titles.domain.Title
import finance.treasury.api.Cash
import finance.treasury.api.CashEntry
import finance.treasury.api.MovementId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.UUID

/**
 * Liquidar um título e estornar a liquidação, com a permissão já conferida na concessão ([CompanyAccess]). O título e o caixa mudam na
 * mesma transação: qualquer recusa, também a da Tesouraria, desfaz os dois. O movimento no caixa é gravado antes da liquidação, que
 * leva o id dele e aponta para ele. Os dois comandos devolvem a ficha do título.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class SettlementCommands(
    private val companies: CompanyLock,
    private val calendar: CompanyDirectory,
    private val titles: TitleRepository,
    private val settlements: SettlementRepository,
    private val cash: Cash,
    private val records: TitleRecords,
    private val gate: TitleGate,
) {
    /** O [draft] chega como função do dia corrente: ele só é conferido depois de o título existir. */
    fun settle(access: CompanyAccess, kind: TitleKind, id: TitleId, request: UUID, draft: (LocalDate) -> SettlementDraft): TitleRecordView {
        val company = access.company
        val prior = locked(company, kind, id)
        val asked = draft(calendar.today(company))
        replayedCreation(settlements.settledBy(company, request)) { it.replays(id, asked) }?.let { return records.of(company, prior) }
        val title = prior.settle(asked)
        val settlement = Settlement(MovementId(UUID.randomUUID()), id, asked)
        val (day, amounts, account) = asked
        cash.record(company, CashEntry(settlement.id, account, day, title.flow, amounts.cash, title.details.description))
        settlements.create(company, settlement, request)
        titles.lower(company, id, amounts.principal)
        return gate.done(access, AuditedOperation.TITLE_SETTLE, title, detail(settlement.id))
    }

    /** Devolve o principal ao saldo do título e o dinheiro ao caixa. A liquidação e o estorno continuam na ficha. */
    fun reverse(
        access: CompanyAccess,
        kind: TitleKind,
        id: TitleId,
        settlement: MovementId,
        request: UUID,
        date: LocalDate,
        reason: String,
    ): TitleRecordView {
        val company = access.company
        val prior = locked(company, kind, id)
        val settled = settlements.find(company, id, settlement) ?: notFound { "Liquidação não encontrada" }
        replayedCreation(settlements.reversedBy(company, request)) { it.wasReversed(settlement, date, reason) }
            ?.let { return records.of(company, prior) }
        val reversal = settled.reverse(date, reason, calendar.today(company))
        val movement = MovementId(UUID.randomUUID())
        cash.reverse(company, settlement, movement, date)
        settlements.reverse(company, settlement, movement, reversal, request)
        val principal = settled.draft.amounts.principal
        titles.raise(company, id, principal)
        return gate.done(access, AuditedOperation.TITLE_SETTLEMENT_REVERSE, prior.restore(principal), detail(settlement))
    }

    private fun locked(company: CompanyId, kind: TitleKind, id: TitleId): Title {
        companies.lock(company)
        return titles.find(company, kind, id) ?: notFound { TITLE_MISSING }
    }

    /** No estorno também vai a liquidação que a pessoa viu. O motivo não: ele pode citar uma pessoa, e o histórico não o apaga. */
    private fun detail(settlement: MovementId) = "Liquidação ${settlement.value}"
}

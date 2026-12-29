package finance.titles.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyLock
import finance.access.api.changedFields
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.InstallmentPlan
import finance.titles.domain.Title
import finance.titles.domain.TitleDetails
import finance.titles.domain.TitleEdit
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Lançar, editar e cancelar títulos, com a permissão já conferida na concessão ([CompanyAccess]). Cada comando trava a empresa antes de
 * ler: a chave do pedido, a revisão, o parceiro e a conta do plano são conferidos sem ninguém gravando ao lado. Todos devolvem a ficha.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class TitleCommands(
    private val companies: CompanyLock,
    private val titles: TitleRepository,
    private val names: TitleNames,
    private val records: TitleRecords,
    private val gate: TitleGate,
) {
    /**
     * Lança o [total] em parcelas e devolve a ficha da primeira. O mesmo pedido ([request]) com os mesmos dados devolve o que ele já
     * lançou, também quando alguém já liquidou uma delas. O histórico ganha uma linha por pedido, na primeira parcela.
     */
    fun issue(access: CompanyAccess, kind: TitleKind, request: UUID, total: TitleDetails, installments: Int): TitleRecordView {
        val company = access.company
        companies.lock(company)
        // O único 409 deste comando é o do pedido que já lançou: a tela, ao recebê-lo, avisa que a primeira tentativa foi gravada. Outra
        // recusa com 409 aqui tornaria o aviso falso.
        replayedCreation(titles.issuedBy(company, request).ifEmpty { null }) { InstallmentPlan.replays(it, kind, total, installments) }
            ?.let { return records.of(company, it.first()) }
        names.require(company, kind, total, prior = null)
        val issued = InstallmentPlan.issue(request, kind, total, installments)
        titles.create(company, issued)
        val first = issued.first()
        val detail = if (issued.size == 1) revision(first) else "${issued.size} parcelas"
        return gate.done(access, AuditedOperation.TITLE_ISSUE, first, detail)
    }

    /**
     * Muda só esta parcela. A mesma edição, reenviada por quem não recebeu a resposta, devolve a ficha como ela a deixou. O histórico
     * guarda o valor de antes e o novo, porque a edição grava por cima; sem mudança de valor, só a revisão.
     */
    fun edit(access: CompanyAccess, kind: TitleKind, id: TitleId, edit: TitleEdit): TitleRecordView {
        val company = access.company
        val prior = locked(company, kind, id)
        replayedEdit(prior, prior.revision, edit.revision) { it.replays(edit) }?.let { return records.of(company, it) }
        val title = prior.change(edit)
        names.require(company, kind, edit.details, prior.details)
        titles.update(company, title)
        val change = changedFields(listOf(Triple("amount", prior.details.amount, title.details.amount)))
        return gate.done(access, AuditedOperation.TITLE_EDIT, title, change.ifEmpty { revision(title) })
    }

    /** O cancelamento repetido com o mesmo motivo devolve a ficha, sem outra linha no histórico. */
    fun cancel(access: CompanyAccess, kind: TitleKind, id: TitleId, reason: String, revision: Int): TitleRecordView {
        val company = access.company
        val prior = locked(company, kind, id)
        if (prior.wasCancelledFor(reason)) return records.of(company, prior)
        val title = prior.cancel(reason, revision)
        titles.update(company, title)
        // Só a revisão no detalhe: o motivo pode citar uma pessoa, e o histórico não o apaga.
        return gate.done(access, AuditedOperation.TITLE_CANCEL, title, revision(title))
    }

    private fun locked(company: CompanyId, kind: TitleKind, id: TitleId): Title {
        companies.lock(company)
        return titles.find(company, kind, id) ?: notFound { TITLE_MISSING }
    }

    private fun revision(title: Title) = "Revisão ${title.revision}"
}

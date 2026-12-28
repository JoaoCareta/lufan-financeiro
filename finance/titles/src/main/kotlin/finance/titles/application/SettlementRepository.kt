package finance.titles.application

import finance.shared.kernel.CompanyId
import finance.titles.api.TitleId
import finance.titles.domain.Settlement
import finance.titles.domain.SettlementReversal
import finance.treasury.api.MovementId
import java.util.UUID

/** As liquidações gravadas, cada uma com o estorno dela. As duas só recebem linhas novas, depois do movimento de mesmo id no caixa. */
interface SettlementRepository {
    /** As do [title], por data e, no mesmo dia, na ordem em que foram gravadas. */
    fun of(company: CompanyId, title: TitleId): List<Settlement>

    /** A liquidação deste título: a de outro não existe para quem pergunta por ele. */
    fun find(company: CompanyId, title: TitleId, id: MovementId): Settlement?

    /** A liquidação que o pedido de chave [request] gravou. */
    fun settledBy(company: CompanyId, request: UUID): Settlement?

    /** A liquidação que o pedido de chave [request] estornou. */
    fun reversedBy(company: CompanyId, request: UUID): Settlement?

    fun create(company: CompanyId, settlement: Settlement, request: UUID)

    /** Grava o [reversal] da liquidação [settlement], com o [id] do movimento que o fez no caixa. */
    fun reverse(company: CompanyId, settlement: MovementId, id: MovementId, reversal: SettlementReversal, request: UUID)
}

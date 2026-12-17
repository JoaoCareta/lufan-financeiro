package finance.parties.application

import finance.parties.api.PartyId
import finance.parties.api.PartySummary
import finance.parties.domain.Party
import finance.parties.domain.PartyFilter
import finance.parties.domain.TaxDocument
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import java.util.UUID

/** Os parceiros gravados. Tudo é da empresa informada: o parceiro de outra não existe aqui. */
interface PartyRepository {
    /** Uma página em ordem alfabética, depois do [cursor] da anterior. */
    fun page(company: CompanyId, filter: PartyFilter, cursor: String?): Page<Party>

    fun find(company: CompanyId, id: PartyId): Party?

    /** O parceiro que o pedido de chave [request] criou. */
    fun createdBy(company: CompanyId, request: UUID): Party?

    /** Quem tem o [document]. */
    fun holder(company: CompanyId, document: TaxDocument): PartyId?

    /** Os que existem entre os [ids]. */
    fun summaries(company: CompanyId, ids: Set<PartyId>): Map<PartyId, PartySummary>

    fun create(company: CompanyId, party: Party, request: UUID)

    fun update(company: CompanyId, party: Party)
}

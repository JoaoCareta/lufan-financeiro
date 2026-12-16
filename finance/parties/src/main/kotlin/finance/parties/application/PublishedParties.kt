package finance.parties.application

import finance.parties.api.Parties
import finance.parties.api.PartyId
import finance.shared.kernel.CompanyId
import org.springframework.stereotype.Service

/** Os parceiros para os outros contextos. */
@Service
class PublishedParties(private val parties: PartyRepository) : Parties {
    override fun summaries(company: CompanyId, ids: Set<PartyId>) = parties.summaries(company, ids)
}

package finance.parties.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.parties.api.PartiesChanged
import finance.parties.api.PartyId
import finance.parties.domain.Party
import finance.parties.domain.PartyDetails
import finance.parties.domain.PartyEdit
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Cadastro e edição de parceiros, com a permissão já conferida na concessão ([CompanyAccess]). Cada comando trava a empresa
 * antes de ler: a chave do pedido, o documento e a revisão são conferidos sem ninguém gravando ao lado.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class PartyCommands(
    private val companies: CompanyLock,
    private val parties: PartyRepository,
    private val audit: OperationAudit,
    private val events: ApplicationEventPublisher,
) {
    /** Um parceiro novo. O mesmo pedido ([request]) com os mesmos dados devolve o que ele já criou. */
    fun register(access: CompanyAccess, request: UUID, details: PartyDetails): PartyView {
        val company = access.company
        companies.lock(company)
        replayedCreation(parties.createdBy(company, request)) { it.replays(details) }?.let { return view(it) }
        val party = Party.register(PartyId(UUID.randomUUID()), details)
        requireOwnDocument(company, party)
        parties.create(company, party, request)
        events.publishEvent(PartiesChanged(company))
        return view(party)
    }

    /** A mesma edição, reenviada por quem não recebeu a resposta, devolve o parceiro como ela o deixou. */
    fun edit(access: CompanyAccess, id: PartyId, edit: PartyEdit): PartyView {
        val company = access.company
        companies.lock(company)
        val prior = stored(company, id)
        replayedEdit(prior, prior.revision, edit.revision) { it.replays(edit) }?.let { return view(it) }
        val party = prior.change(edit)
        requireOwnDocument(company, party)
        parties.update(company, party)
        // Só a revisão no detalhe: o nome e o documento podem ser de uma pessoa, e o histórico não os apaga.
        if (prior.deactivatedBy(party)) {
            audit.record(access.actor, AuditedOperation.PARTY_DEACTIVATE, company, id.value, "Revisão ${party.revision}")
        }
        events.publishEvent(PartiesChanged(company))
        return view(party)
    }

    private fun stored(company: CompanyId, id: PartyId) = parties.find(company, id) ?: notFound { PARTY_MISSING }

    private fun requireOwnDocument(company: CompanyId, party: Party) =
        party.requireOwnDocument(party.details.document?.let { parties.holder(company, it) })

    /** Quem grava vê o cadastro inteiro: a permissão de escrever exige a dos contatos. */
    private fun view(party: Party) = PartyView.of(party, seesContacts = true)
}

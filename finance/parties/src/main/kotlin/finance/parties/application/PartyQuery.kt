package finance.parties.application

import finance.access.api.Authorizer
import finance.access.api.Permission
import finance.parties.api.PartyId
import finance.parties.domain.PartyFilter
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.shared.kernel.notFound
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** A lista e o cadastro para a tela, com os campos que a pessoa pode ver. */
@Service
@Transactional(readOnly = true)
class PartyQuery(private val authorizer: Authorizer, private val parties: PartyRepository) {
    fun page(actor: Actor, company: CompanyId, search: PartySearch): Page<PartyView> {
        val seesContacts = seesContacts(actor, company)
        val filter = PartyFilter.of(search.text, search.role, search.active, seesDocuments = seesContacts)
        return parties.page(company, filter, search.after).map { page -> page.map { PartyView.of(it, seesContacts) } }
    }

    fun party(actor: Actor, company: CompanyId, id: PartyId): PartyView {
        val seesContacts = seesContacts(actor, company)
        return PartyView.of(parties.find(company, id) ?: notFound { PARTY_MISSING }, seesContacts)
    }

    /** Exige a consulta de parceiros e diz se ela alcança o documento e os contatos. */
    private fun seesContacts(actor: Actor, company: CompanyId) =
        authorizer.scope(actor, Permission.PARTIES_OPEN, company).allowsField(Permission.PARTIES_CONTACTS)
}

/** O que a pessoa pediu na lista, como veio; [after] é o cursor da página anterior. */
data class PartySearch(val text: String?, val role: String?, val active: Boolean?, val after: String?)

internal const val PARTY_MISSING = "Parceiro não encontrado"

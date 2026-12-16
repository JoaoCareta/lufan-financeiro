package finance.parties.adapters.web

import finance.parties.api.PartyRole
import finance.parties.domain.Contacts
import finance.parties.domain.PartyDetails
import finance.parties.domain.PartyEdit
import finance.parties.domain.PartyName
import finance.parties.domain.PartyRoles
import finance.parties.domain.TaxDocument
import java.util.UUID

/** Corpo do cadastro. O [requestId] nasce na tela, um por parceiro novo: o reenvio do mesmo pedido leva o mesmo. */
data class NewParty(
    val requestId: UUID,
    val name: String,
    val roles: List<PartyRole>,
    val document: String?,
    val email: String?,
    val phone: String?,
    val address: String?,
) {
    fun details() = details(name, roles, document, Contacts.of(email, phone, address))
}

/** Corpo da edição: o cadastro inteiro, com a revisão lida. O campo opcional que falta fica sem valor. */
data class EditedParty(
    val name: String,
    val roles: List<PartyRole>,
    val document: String?,
    val email: String?,
    val phone: String?,
    val address: String?,
    val active: Boolean,
    val revision: Int,
) {
    fun edit() = PartyEdit(details(name, roles, document, Contacts.of(email, phone, address)), active, revision)
}

private fun details(name: String, roles: List<PartyRole>, document: String?, contacts: Contacts) =
    PartyDetails(PartyName.of(name), PartyRoles.of(roles), TaxDocument.optional(document), contacts)

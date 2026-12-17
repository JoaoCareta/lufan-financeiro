package finance.parties.application

import finance.parties.api.PartyRole
import finance.parties.domain.Party
import java.util.UUID

/**
 * O parceiro como a API o devolve. Para quem não tem a permissão deles, o documento e os contatos vão nulos, como os que
 * ninguém informou.
 */
data class PartyView(
    val id: UUID,
    val name: String,
    val roles: Set<PartyRole>,
    val document: String?,
    val email: String?,
    val phone: String?,
    val address: String?,
    val active: Boolean,
    val revision: Int,
) {
    companion object {
        fun of(party: Party, seesContacts: Boolean): PartyView {
            val contacts = party.details.contacts.takeIf { seesContacts }
            return PartyView(
                id = party.id.value,
                name = party.details.name.text,
                roles = party.details.roles.all,
                document = party.details.document?.text.takeIf { seesContacts },
                email = contacts?.email,
                phone = contacts?.phone,
                address = contacts?.address,
                active = party.active,
                revision = party.revision,
            )
        }
    }
}

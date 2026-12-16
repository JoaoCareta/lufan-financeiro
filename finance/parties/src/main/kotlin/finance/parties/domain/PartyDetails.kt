package finance.parties.domain

import finance.parties.api.PartyRole
import finance.shared.kernel.Email
import finance.shared.kernel.Text
import finance.shared.kernel.ensure

/** Nome do parceiro: a razão social, o nome fantasia ou o nome da pessoa, como a empresa o chama. */
@JvmInline
value class PartyName private constructor(val text: String) {
    companion object {
        private const val LONGEST = 160

        fun of(raw: String) = PartyName(Text.of(raw, LONGEST) { "Informe um nome de até $LONGEST caracteres" })
    }
}

/** Os papéis do parceiro na empresa: ao menos um, na ordem de [PartyRole]. */
@JvmInline
value class PartyRoles private constructor(val all: Set<PartyRole>) {
    companion object {
        fun of(roles: Collection<PartyRole>): PartyRoles {
            ensure(roles.isNotEmpty()) { "Escolha ao menos um papel" }
            return PartyRoles(roles.toSortedSet())
        }
    }
}

/** Como falar com o parceiro. Tudo é opcional, e o campo em branco é nulo. */
@ConsistentCopyVisibility
data class Contacts private constructor(val email: String?, val phone: String?, val address: String?) {
    companion object {
        private const val LONGEST_PHONE = 40
        private const val LONGEST_ADDRESS = 255

        fun of(email: String?, phone: String?, address: String?) = Contacts(
            filled(email)?.let(Email::of),
            filled(phone)?.also { ensure(it.length <= LONGEST_PHONE) { "Informe um telefone de até $LONGEST_PHONE caracteres" } },
            filled(address)?.also { ensure(it.length <= LONGEST_ADDRESS) { "Informe um endereço de até $LONGEST_ADDRESS caracteres" } },
        )

        private fun filled(raw: String?) = raw?.let(Text::clean)?.ifEmpty { null }
    }
}

/** O que uma pessoa informa sobre o parceiro, já conferido campo a campo. Dois iguais descrevem o mesmo cadastro. */
data class PartyDetails(val name: PartyName, val roles: PartyRoles, val document: TaxDocument?, val contacts: Contacts)

/** A edição de quem leu a [revision]: o cadastro inteiro, com a situação. */
data class PartyEdit(val details: PartyDetails, val active: Boolean, val revision: Int)

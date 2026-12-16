package finance.parties.domain

import finance.parties.api.PartyRole
import finance.shared.kernel.Search
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed

/** Quais parceiros a lista mostra: os de [name] ou de [document] parecido com a busca, do papel e na situação pedidos. */
class PartyFilter private constructor(val name: String?, val document: String?, val role: PartyRole?, val active: Boolean?) {
    companion object {
        /** Parte de um documento gravado: só algarismos e letras sem acento. O começo de um CNPJ pode ser todo de letras. */
        private val DOCUMENT_PART = Regex("""[0-9A-Z]+""")

        /** Quem não vê o documento ([seesDocuments]) também não busca por ele: o resultado da busca o revelaria. */
        fun of(search: String?, role: String?, active: Boolean?, seesDocuments: Boolean): PartyFilter {
            val name = Search.of(search)
            val document = name?.takeIf { seesDocuments }?.let(TaxDocument::unpunctuated)?.takeIf(DOCUMENT_PART::matches)
            return PartyFilter(name, document, role?.let { ensureNotNull(keyed<PartyRole>(it)) { "Papel desconhecido" } }, active)
        }
    }
}

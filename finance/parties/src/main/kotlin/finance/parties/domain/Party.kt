package finance.parties.domain

import finance.parties.api.PartyId
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.requireRevision

/**
 * Parceiro da empresa: cliente, fornecedor, colaborador ou mais de um deles. Não muda depois de criado: cada comportamento
 * devolve o parceiro que ele passa a ser, e a [revision] conta as edições.
 */
class Party private constructor(val id: PartyId, val details: PartyDetails, val active: Boolean, val revision: Int) {
    /** Recusa a edição de quem leu outra revisão: ela desfaria o que a outra pessoa gravou. */
    fun change(edit: PartyEdit): Party {
        requireRevision(revision, edit.revision)
        val changed = Party(id, edit.details, active, revision + 1)
        return if (edit.active) changed.reactivate() else changed.deactivate()
    }

    /** O inativo continua no cadastro e nos registros que já o citam, e só deixa de ser oferecido aos novos. */
    private fun deactivate() = Party(id, details, active = false, revision)

    private fun reactivate() = Party(id, details, active = true, revision)

    /** Este parceiro estava ativo e, na edição que deu o [next], deixou de estar. */
    fun deactivatedBy(next: Party) = active && !next.active

    /** Um pedido repetido com os mesmos dados devolve o parceiro já criado, desde que ele ainda não tenha sido editado. */
    fun replays(details: PartyDetails) = revision == FIRST_REVISION && this.details == details

    /** Na empresa, um documento é de um parceiro só, ativo ou não; o [holder] é quem já o tem. */
    fun requireOwnDocument(holder: PartyId?) =
        ensureNoConflict(holder == null || holder == id) { "Já existe um parceiro com este documento" }

    companion object {
        private const val FIRST_REVISION = 1

        fun register(id: PartyId, details: PartyDetails) = Party(id, details, active = true, FIRST_REVISION)

        /** O parceiro como foi gravado. */
        fun stored(id: PartyId, details: PartyDetails, active: Boolean, revision: Int) = Party(id, details, active, revision)
    }
}

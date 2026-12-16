package finance.access.domain

import finance.shared.kernel.conflict

/** Nome de uma pessoa ou de um perfil. */
internal const val RECORD_NAME_MAX = 128

/** Toda edição informa a revisão que a pessoa leu; uma revisão diferente indica edição concorrente. */
fun requireRevision(actual: Int, expected: Int?) {
    if (actual != expected) staleRecord()
}

fun staleRecord(): Nothing = conflict { "O cadastro foi alterado. Atualize a página." }

/**
 * Criação com id escolhido pelo cliente: a repetição dos mesmos dados devolve o gravado ([existing], desta empresa). O id em
 * uso com outro conteúdo, nesta ou em outra empresa ([taken]), recusa como cadastro alterado, sem dizer onde ele existe.
 */
fun <T : Any> replayedCreation(existing: T?, taken: Boolean, replays: (T) -> Boolean): T? {
    if (existing != null && replays(existing)) return existing
    if (taken) staleRecord()
    return null
}

package finance.shared.kernel

/** Toda edição de cadastro informa a revisão que a pessoa leu; uma revisão diferente indica edição concorrente. */
fun requireRevision(actual: Int, expected: Int?) {
    if (actual != expected) staleRecord()
}

fun staleRecord(): Nothing = conflict { "Este cadastro mudou; recarregue antes de salvar" }

/**
 * Criação com a chave escolhida pelo cliente: a repetição dos mesmos dados devolve o gravado ([existing], desta empresa). A
 * chave em uso com outro conteúdo recusa como cadastro alterado, sem dizer onde. A chave que vale além desta empresa diz em [taken]
 * se alguma outra já a usa.
 */
fun <T : Any> replayedCreation(existing: T?, taken: Boolean = existing != null, replays: (T) -> Boolean): T? {
    if (existing != null && replays(existing)) return existing
    if (taken) staleRecord()
    return null
}

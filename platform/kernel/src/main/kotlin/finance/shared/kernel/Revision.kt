package finance.shared.kernel

/** A revisão do cadastro que ninguém editou ainda. */
const val FIRST_REVISION = 1

/** Toda edição de cadastro informa a revisão que a pessoa leu; uma revisão diferente indica edição concorrente. */
fun requireRevision(actual: Int, expected: Int) {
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

/**
 * Edição reenviada depois de uma resposta perdida: quem leu a revisão [read] encontra a seguinte, com tudo o que pediu já gravado, e
 * recebe o gravado ([existing]), como da primeira vez. Nulo é uma edição a fazer, com a revisão ainda por conferir ([requireRevision]).
 */
fun <T : Any> replayedEdit(existing: T, actual: Int, read: Int, replays: (T) -> Boolean): T? =
    existing.takeIf { actual == read + 1 && replays(it) }

package finance.shared.kernel

/**
 * Fato ocorrido numa empresa. Publicado na transação do comando; quem escuta reage somente depois do commit, de modo que um
 * rollback não avisa ninguém. Cada contexto publica os seus fatos de negócio na própria `api`.
 */
interface CompanyEvent {
    val company: CompanyId
}

package finance.shared.kernel

/**
 * Texto que a tela mostra como veio. A camada de aplicação monta o valor tipado; a frase em português (`Ana (Removido)`,
 * `Sem acesso`) é escrita pelo adaptador web, na serialização. Dinheiro não passa por aqui: trafega como [Money].
 */
sealed interface Shown {
    data class Plain(val text: String) : Shown

    /** Nome de uma conta; a removida sai marcada como tal. */
    data class Account(val name: String, val removed: Boolean) : Shown

    /** As ações liberadas num módulo, pelos rótulos; nenhuma é a falta de acesso. */
    data class Granted(val actions: List<String>) : Shown
}

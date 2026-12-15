package finance.shared.kernel

import java.math.BigDecimal

/**
 * Valor de um campo rotulado que a tela mostra como veio. A camada de aplicação monta o valor tipado; o texto em português
 * (`R$ 12,50`, `12,5%`) é escrito pelo adaptador web, na serialização.
 */
sealed interface Shown {
    data class Reais(val money: Money) : Shown

    /** Percentual em pontos: `12.5` é 12,5%. */
    data class Percent(val points: BigDecimal) : Shown

    data class Plain(val text: String) : Shown

    /** Nome de uma conta; a removida sai marcada como tal. */
    data class Account(val name: String, val removed: Boolean) : Shown

    /** As ações liberadas num módulo, pelos rótulos; nenhuma é a falta de acesso. */
    data class Granted(val actions: List<String>) : Shown
}

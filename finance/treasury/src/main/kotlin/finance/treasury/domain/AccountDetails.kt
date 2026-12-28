package finance.treasury.domain

import finance.shared.kernel.Keyed
import finance.shared.kernel.Text
import finance.shared.kernel.ensure

/** O que a conta é: uma conta em banco ou o dinheiro guardado na empresa. */
enum class AccountKind(override val key: String) : Keyed {
    BANK("bank"),
    CASH("cash"),
    ;

    override fun toString() = key
}

/** Nome da conta financeira, como a empresa a chama. */
@JvmInline
value class AccountName private constructor(val text: String) {
    /** O mesmo nome para quem lê: sem diferenciar caixa nem acento. */
    fun matches(other: AccountName) = Text.key(text) == Text.key(other.text)

    companion object {
        fun of(raw: String) = AccountName(Text.name(raw))
    }
}

/** Onde fica a conta em banco. A agência e o número são opcionais. */
@ConsistentCopyVisibility
data class BankDetails private constructor(val bank: String, val branch: String?, val number: String?) {
    companion object {
        private const val BANK_MAX = 80
        private const val NUMBER_MAX = 20

        /** Os dados bancários de uma conta do tipo [kind]: a que não é em banco não tem nenhum, e devolve nulo. */
        fun of(kind: AccountKind, bank: String?, branch: String?, number: String?): BankDetails? {
            val numbers = listOf(branch, number).map(Text::optional)
            if (kind == AccountKind.CASH) {
                ensure((numbers + Text.optional(bank)).all { it == null }) { "Dados bancários são só de conta em banco" }
                return null
            }
            val name = Text.of(bank.orEmpty(), BANK_MAX) { "Informe o banco com até $BANK_MAX caracteres" }
            ensure(numbers.all { it == null || it.length <= NUMBER_MAX }) {
                "Informe agência e conta com até $NUMBER_MAX caracteres"
            }
            return BankDetails(name, numbers.first(), numbers.last())
        }
    }
}

/** O que uma pessoa informa sobre a conta, já conferido campo a campo. Só a conta em banco tem [bank], e é ele que diz o [kind]. */
data class AccountDetails(val name: AccountName, val bank: BankDetails?) {
    val kind: AccountKind get() = if (bank == null) AccountKind.CASH else AccountKind.BANK
}

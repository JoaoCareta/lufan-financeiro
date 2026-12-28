package finance.treasury.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Caps
import finance.shared.kernel.Money
import finance.shared.kernel.moneyText
import java.time.LocalDate

/** O saldo inicial da conta: quanto havia nela no começo do dia [date]. Negativo quando ela já devia ao banco. */
@ConsistentCopyVisibility
data class Opening private constructor(val date: LocalDate, val amount: Money) {
    companion object {
        /** O [amount] digitado é sempre positivo: quem diz que a conta devia é [overdrawn]. */
        fun of(date: LocalDate, amount: String, overdrawn: Boolean, today: LocalDate): Opening {
            val value = moneyText(amount, Caps.DOCUMENT) { "Informe o saldo inicial com até duas casas decimais" }
            return Opening(BusinessDate.of(date, today), if (overdrawn) Money.ZERO - value else value)
        }

        /** O saldo inicial como foi gravado, com sinal. */
        fun stored(date: LocalDate, amount: Money) = Opening(date, amount)
    }
}

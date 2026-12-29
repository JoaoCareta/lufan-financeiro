package finance.titles.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Caps
import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed
import finance.shared.kernel.moneyText
import finance.titles.api.TitleId
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.MovementId
import java.time.LocalDate

/** Como a pessoa pagou ou recebeu. Não diz de que conta: isso é [SettlementDraft.account]. */
enum class PaymentMethod(override val key: String) : Keyed {
    CASH("cash"),
    PIX("pix"),
    CARD("card"),
    BOLETO("boleto"),
    TRANSFER("transfer"),
    ;

    override fun toString() = key
}

/** Os valores de uma liquidação. Só o [principal] baixa do saldo do título. */
@ConsistentCopyVisibility
data class SettlementAmounts private constructor(val principal: Money, val interest: Money, val fine: Money, val discount: Money) {
    /** O que passa pelo caixa. */
    val cash: Money get() = principal + interest + fine - discount

    companion object {
        /** Os valores como a pessoa os digitou. O principal vai até o teto de um documento: até o saldo, quem confere é [Title.settle]. */
        fun of(principal: String, interest: String, fine: String, discount: String): SettlementAmounts {
            val amounts = SettlementAmounts(
                moneyText(principal, Caps.DOCUMENT) { principalUpTo(Money.of(Caps.DOCUMENT)) },
                extra(interest),
                extra(fine),
                extra(discount),
            )
            ensure(amounts.discount == Money.ZERO || amounts.cash > Money.ZERO) {
                "O desconto precisa ser menor que a soma do principal, dos juros e da multa"
            }
            return amounts
        }

        /** Os valores como foram gravados. */
        fun stored(principal: Money, interest: Money, fine: Money, discount: Money) = SettlementAmounts(principal, interest, fine, discount)

        private fun extra(text: String) = moneyText(text, Caps.DOCUMENT) { "Informe juros, multa e desconto com até duas casas decimais" }
    }
}

internal fun principalUpTo(limit: Money) = "Informe o principal de até ${Caps.amount(limit.amount)}"

/** O que uma pessoa informa sobre a liquidação. Duas iguais, no mesmo título, pedem a mesma. */
@ConsistentCopyVisibility
data class SettlementDraft private constructor(
    val date: LocalDate,
    val amounts: SettlementAmounts,
    val account: FinancialAccountId,
    val method: PaymentMethod,
) {
    companion object {
        /** [today] é o dia da empresa: não se liquida no futuro. */
        fun of(date: LocalDate, amounts: SettlementAmounts, account: FinancialAccountId, method: String, today: LocalDate) =
            SettlementDraft(
                BusinessDate.of(date, today),
                amounts,
                account,
                ensureNotNull(keyed<PaymentMethod>(method)) { "Meio de pagamento desconhecido" },
            )

        /** A liquidação como foi gravada. */
        fun stored(date: LocalDate, amounts: SettlementAmounts, account: FinancialAccountId, method: PaymentMethod) =
            SettlementDraft(date, amounts, account, method)
    }
}

/** O estorno de uma liquidação: o dia em que foi feito e o motivo. */
data class SettlementReversal(val date: LocalDate, val reason: String)

/**
 * Uma liquidação do título [title]. Não se altera nem se apaga: o que a desfaz é o [reversal]. O [id] é o do movimento dela no caixa.
 */
class Settlement(val id: MovementId, val title: TitleId, val draft: SettlementDraft, val reversal: SettlementReversal? = null) {
    /** O estorno desta liquidação, inteira, no dia [date]. */
    fun reverse(date: LocalDate, reason: String, today: LocalDate): SettlementReversal {
        ensureNoConflict(reversal == null) { "Esta liquidação já foi estornada" }
        BusinessDate.of(date, today)
        ensure(date >= draft.date) { "O estorno não pode ser anterior à liquidação" }
        return SettlementReversal(date, reasonOf(reason))
    }

    /** Um pedido repetido com os mesmos dados, no mesmo título, devolve a liquidação já feita, também a que alguém já estornou. */
    fun replays(title: TitleId, draft: SettlementDraft) = this.title == title && this.draft == draft

    /** O estorno que o pedido repetido quer: o desta liquidação, no mesmo dia e com o mesmo motivo. */
    fun wasReversed(settlement: MovementId, date: LocalDate, reason: String) =
        id == settlement && reversal == SettlementReversal(date, Text.clean(reason))
}

package finance.titles.domain

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.Caps
import finance.shared.kernel.DueDate
import finance.shared.kernel.Money
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.moneyText
import java.time.LocalDate
import java.time.YearMonth

/** O que se escreve num título. O documento e a observação são opcionais, e em branco são nulos. */
@ConsistentCopyVisibility
data class TitleText private constructor(val description: String, val document: String?, val note: String?) {
    companion object {
        private const val LONGEST_DOCUMENT = 60
        private const val LONGEST_NOTE = 500

        fun of(description: String, document: String?, note: String?) = TitleText(
            Text.description(description),
            Text.optional(document)?.also {
                ensure(it.length <= LONGEST_DOCUMENT) { "Informe um documento de até $LONGEST_DOCUMENT caracteres" }
            },
            Text.optional(note)?.also {
                ensure(it.length <= LONGEST_NOTE) { "Informe uma observação de até $LONGEST_NOTE caracteres" }
            },
        )
    }
}

/**
 * O que uma pessoa informa sobre o título, já conferido campo a campo. Dois iguais descrevem o mesmo. A [competence] é o mês a que a
 * receita ou a despesa pertence, e não depende do vencimento.
 */
@ConsistentCopyVisibility
data class TitleDetails private constructor(
    val party: PartyId?,
    val account: ChartAccountId,
    val text: TitleText,
    val competence: YearMonth,
    val dueDate: LocalDate,
    val amount: Money,
) {
    val description: String get() = text.description
    val document: String? get() = text.document
    val note: String? get() = text.note

    /** Estes dados numa das parcelas, com o vencimento e o valor dela. */
    internal fun part(dueDate: LocalDate, amount: Money) = copy(dueDate = dueDate, amount = amount)

    companion object {
        private val competences = YearMonth.of(2000, 1)..YearMonth.of(2100, 12)

        fun of(
            party: PartyId?,
            account: ChartAccountId,
            text: TitleText,
            competence: YearMonth,
            dueDate: LocalDate,
            amount: Money,
        ): TitleDetails {
            ensure(competence in competences) { "Informe uma competência entre 2000 e 2100" }
            ensure(amount > Money.ZERO) { NOT_AN_AMOUNT }
            return TitleDetails(party, account, text, competence, DueDate.of(dueDate), amount)
        }
    }
}

private const val NOT_AN_AMOUNT = "Informe um valor maior que zero, com até duas casas decimais"

/** O valor digitado de um título. */
fun titleAmount(text: String): Money = moneyText(text, Caps.DOCUMENT) { NOT_AN_AMOUNT }

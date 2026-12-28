package finance.titles.adapters.web

import com.fasterxml.jackson.annotation.JsonProperty
import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.titles.domain.DuePeriod
import finance.titles.domain.SettlementAmounts
import finance.titles.domain.SettlementDraft
import finance.titles.domain.TitleDetails
import finance.titles.domain.TitleEdit
import finance.titles.domain.TitleFilter
import finance.titles.domain.TitleText
import finance.titles.domain.titleAmount
import finance.treasury.api.FinancialAccountId
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.format.annotation.DateTimeFormat.ISO
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** Os filtros da lista, como vêm no endereço; [after] é o cursor da página anterior. As datas vão em ISO, em qualquer idioma. */
data class TitleSearch(
    val search: String?,
    val status: String?,
    val overdue: Boolean?,
    @param:DateTimeFormat(iso = ISO.DATE) @field:DateTimeFormat(iso = ISO.DATE) val from: LocalDate?,
    @param:DateTimeFormat(iso = ISO.DATE) @field:DateTimeFormat(iso = ISO.DATE) val until: LocalDate?,
    val party: UUID?,
    val account: UUID?,
    val after: String?,
) {
    fun filterOn(today: LocalDate) =
        TitleFilter.of(search, status, overdue, DuePeriod.of(from, until), party?.let(::PartyId), account?.let(::ChartAccountId), today)
}

/**
 * Corpo do lançamento. O [requestId] nasce na tela, um por lançamento: o reenvio do mesmo pedido leva o mesmo. O [amount] é o valor
 * inteiro, e o [dueDate], o primeiro vencimento.
 */
data class NewTitle(
    val requestId: UUID,
    val installments: Int,
    val partyId: UUID?,
    val accountId: UUID,
    val description: String,
    val document: String?,
    val note: String?,
    val competence: YearMonth,
    val dueDate: LocalDate,
    val amount: String,
) {
    fun total() = TitleDetails.of(
        partyId?.let(::PartyId),
        ChartAccountId(accountId),
        TitleText.of(description, document, note),
        competence,
        dueDate,
        titleAmount(amount),
    )
}

/**
 * Corpo da edição de uma parcela: o título inteiro, com a revisão lida. O campo opcional sem valor vai nulo: o que falta é recusado,
 * porque gravar a falta apagaria o que estava lá.
 */
data class EditedTitle(
    @param:JsonProperty(required = true) val partyId: UUID?,
    val accountId: UUID,
    val description: String,
    @param:JsonProperty(required = true) val document: String?,
    @param:JsonProperty(required = true) val note: String?,
    val competence: YearMonth,
    val dueDate: LocalDate,
    val amount: String,
    val revision: Int,
) {
    fun edit() = TitleEdit(
        TitleDetails.of(
            partyId?.let(::PartyId),
            ChartAccountId(accountId),
            TitleText.of(description, document, note),
            competence,
            dueDate,
            titleAmount(amount),
        ),
        revision,
    )
}

/** Corpo do cancelamento, com a revisão lida: quem cancela sabe o que está cancelando. */
data class TitleCancellation(val reason: String, val revision: Int)

/**
 * Corpo da liquidação. O [requestId] é como o de [NewTitle]. Os juros, a multa e o desconto vão sempre, zerados quando não há: o que
 * falta é recusado, e não entendido como zero.
 */
data class NewSettlement(
    val requestId: UUID,
    val date: LocalDate,
    val principal: String,
    val interest: String,
    val fine: String,
    val discount: String,
    val accountId: UUID,
    val method: String,
) {
    fun draftOn(today: LocalDate) = SettlementDraft.of(
        date,
        SettlementAmounts.of(principal, interest, fine, discount),
        FinancialAccountId(accountId),
        method,
        today,
    )
}

/** Corpo do estorno de uma liquidação, com o dia dele e o motivo. */
data class ReversedSettlement(val requestId: UUID, val date: LocalDate, val reason: String)

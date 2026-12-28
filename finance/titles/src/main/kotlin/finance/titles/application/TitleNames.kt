package finance.titles.application

import finance.access.api.CompanyDirectory
import finance.chart.api.ChartAccounts
import finance.parties.api.Parties
import finance.shared.kernel.CompanyId
import finance.titles.api.TitleKind
import finance.titles.domain.Classification
import finance.titles.domain.Title
import finance.titles.domain.TitleDetails
import org.springframework.stereotype.Component

/** O parceiro e a conta do plano que os títulos citam, pedidos aos donos deles com uma chamada a cada um. */
@Component
class TitleNames(private val parties: Parties, private val accounts: ChartAccounts, private val calendar: CompanyDirectory) {
    /** Os [titles] como a tela os mostra, com o vencido pelo dia da empresa. */
    fun views(company: CompanyId, titles: List<Title>): List<TitleView> {
        val today = calendar.today(company)
        val named = parties.summaries(company, titles.mapNotNull { it.details.party }.toSet())
        val classified = accounts.summaries(company, titles.map { it.details.account }.toSet())
        return titles.map { TitleView.of(it, named[it.details.party], classified.getValue(it.details.account), today) }
    }

    /** A ficha do [title], com as parcelas do lançamento dele ([siblings]). */
    fun record(company: CompanyId, title: Title, siblings: List<Title>): TitleRecordView {
        val today = calendar.today(company)
        return TitleRecordView(views(company, listOf(title)).single(), siblings.map { InstallmentView.of(it, today) })
    }

    /** Recusa a classificação que não vale na empresa, que quem pergunta já travou. [prior] é o título antes da edição. */
    fun require(company: CompanyId, kind: TitleKind, details: TitleDetails, prior: TitleDetails?) {
        val party = details.party?.let { parties.summaries(company, setOf(it))[it] }
        val account = accounts.summaries(company, setOf(details.account))[details.account]
        Classification.require(kind, details, party, account, prior)
    }
}

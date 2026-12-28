package finance.titles.application

import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.Title
import finance.titles.domain.TitleFilter
import java.util.UUID

/** Os títulos gravados. Tudo é da empresa informada: o título de outra não existe aqui. */
interface TitleRepository {
    /** Uma página em ordem de vencimento, depois do [cursor] da anterior. */
    fun page(company: CompanyId, kind: TitleKind, filter: TitleFilter, cursor: String?): Page<Title>

    /** Os totais de tudo o que o [filter] acha, e não só da página. */
    fun totals(company: CompanyId, kind: TitleKind, filter: TitleFilter): TitleTotals

    /** O título desta natureza: o da outra não existe para quem pergunta por esta. */
    fun find(company: CompanyId, kind: TitleKind, id: TitleId): Title?

    /** As parcelas que o pedido de chave [plan] lançou, na ordem; nenhuma, se ele ainda não lançou. */
    fun issuedBy(company: CompanyId, plan: UUID): List<Title>

    fun create(company: CompanyId, titles: List<Title>)

    fun update(company: CompanyId, title: Title)

    /** Baixa o [principal] do saldo. Falha se ele não couber: a regra já conferiu, e o banco confere de novo no próprio comando. */
    fun lower(company: CompanyId, id: TitleId, principal: Money)

    /** Devolve o [principal] ao saldo. Falha se ele passar do valor do título. */
    fun raise(company: CompanyId, id: TitleId, principal: Money)
}

/** Quantos títulos o filtro acha, o valor deles e o saldo por liquidar. O cancelado conta em [count] e não soma nos outros dois. */
data class TitleTotals(val count: Int, val amount: Money, val balance: Money)

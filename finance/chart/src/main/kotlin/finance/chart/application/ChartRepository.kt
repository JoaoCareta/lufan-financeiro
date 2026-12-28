package finance.chart.application

import finance.chart.domain.Chart
import finance.chart.domain.ChartAccount
import finance.chart.domain.ChartGroup
import finance.shared.kernel.CompanyId
import java.util.UUID

/** O plano de contas gravado. Tudo é da empresa informada: o grupo e a conta de outra não existem aqui. */
interface ChartRepository {
    /** A árvore inteira, com os inativos: os grupos por natureza e nome, e as contas por código, com as sem código no fim, e nome. */
    fun chart(company: CompanyId): Chart

    /** O grupo que o pedido de chave [request] criou. */
    fun groupCreatedBy(company: CompanyId, request: UUID): ChartGroup?

    /** A conta que o pedido de chave [request] criou. */
    fun accountCreatedBy(company: CompanyId, request: UUID): ChartAccount?

    fun create(company: CompanyId, group: ChartGroup, request: UUID)

    fun create(company: CompanyId, account: ChartAccount, request: UUID)

    fun update(company: CompanyId, group: ChartGroup)

    fun update(company: CompanyId, account: ChartAccount)
}

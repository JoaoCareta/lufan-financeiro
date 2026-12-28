package finance.chart.api

import finance.shared.kernel.CompanyEvent
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Keyed
import java.util.UUID

/** Uma conta do plano da empresa. O id sozinho não basta para achá-la: toda leitura leva também a [CompanyId]. */
@JvmInline
value class ChartAccountId(val value: UUID)

/** O que a conta classifica: o que entra ou o que sai. Quem a dá é o grupo. */
enum class Nature(override val key: String) : Keyed {
    REVENUE("revenue"),
    EXPENSE("expense"),
    ;

    override fun toString() = key
}

/** A conta como outro contexto a cita. [usable]: a conta e o grupo dela estão ativos. */
data class ChartAccountSummary(
    val id: ChartAccountId,
    val code: String?,
    val name: String,
    val groupName: String,
    val nature: Nature,
    val usable: Boolean,
)

/** O plano de contas para os outros contextos. Não confere permissão: quem pergunta já autorizou o próprio comando. */
fun interface ChartAccounts {
    /**
     * As contas da empresa entre os [ids], inclusive as inativas; a que não existe nela fica fora do mapa. Quem decide pela situação
     * ([ChartAccountSummary.usable]) trava a empresa antes de perguntar: sem a trava, a conta pode ser inativada entre a resposta e a
     * gravação.
     */
    fun summaries(company: CompanyId, ids: Set<ChartAccountId>): Map<ChartAccountId, ChartAccountSummary>
}

/** Um grupo ou uma conta do plano da empresa foi cadastrado, alterado, inativado ou reativado. */
data class ChartChanged(override val company: CompanyId) : CompanyEvent

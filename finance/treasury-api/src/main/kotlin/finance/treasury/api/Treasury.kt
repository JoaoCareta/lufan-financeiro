package finance.treasury.api

import finance.shared.kernel.CompanyEvent
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import java.time.LocalDate
import java.util.UUID

/** Uma conta financeira da empresa: a do banco ou o dinheiro em caixa. O id sozinho não basta para achá-la. */
@JvmInline
value class FinancialAccountId(val value: UUID)

/** Um lançamento do caixa. Quem o pede escolhe o id: o da liquidação de um título é o do movimento dela. */
@JvmInline
value class MovementId(val value: UUID)

/** Para onde o dinheiro vai, visto da conta: entra nela ou sai dela. */
enum class Flow(override val key: String) : Keyed {
    INFLOW("inflow"),
    OUTFLOW("outflow"),
    ;

    override fun toString() = key
}

/** A conta como outro contexto a cita. */
data class FinancialAccountSummary(val id: FinancialAccountId, val name: String, val active: Boolean)

/** As contas financeiras para os outros contextos. Não confere permissão: quem pergunta já autorizou o próprio comando. */
fun interface FinancialAccounts {
    /** As contas da empresa entre os [ids], inclusive as inativas; a que não existe nela fica fora do mapa. */
    fun summaries(company: CompanyId, ids: Set<FinancialAccountId>): Map<FinancialAccountId, FinancialAccountSummary>
}

/** Um lançamento a gravar. [amount] é sempre positivo: o sentido está em [flow]. */
data class CashEntry(
    val movement: MovementId,
    val account: FinancialAccountId,
    val date: LocalDate,
    val flow: Flow,
    val amount: Money,
    val description: String,
)

/**
 * O caixa que outro contexto movimenta. Grava na transação de quem chama, que já travou a empresa: sem transação, falha. A recusa
 * desfaz o comando inteiro, e quem chama nunca a captura.
 */
interface Cash {
    /** Lança o [entry]. Recusa a conta desconhecida ou inativa e a data anterior ao saldo inicial dela. */
    fun record(company: CompanyId, entry: CashEntry)

    /**
     * Desfaz o [movement] com outro lançamento, no sentido contrário. A conta inativa o aceita: o dinheiro volta para onde estava. O
     * lado de uma transferência não: ela se estorna inteira, na Tesouraria.
     */
    fun reverse(company: CompanyId, movement: MovementId, reversal: MovementId, date: LocalDate)
}

/**
 * Uma conta financeira foi cadastrada ou alterada, ou uma transferência foi feita ou estornada. O lançamento gravado pela porta [Cash]
 * não publica este fato: quem chama publica o dele, depois da última gravação do comando.
 */
data class TreasuryChanged(override val company: CompanyId) : CompanyEvent

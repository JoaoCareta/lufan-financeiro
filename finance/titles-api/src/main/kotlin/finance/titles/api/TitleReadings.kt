package finance.titles.api

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import java.time.LocalDate
import java.time.YearMonth

/** O valor dos títulos de uma conta num mês de competência. */
data class AccruedAmount(val month: YearMonth, val kind: TitleKind, val account: ChartAccountId, val amount: Money)

/**
 * Liquidações menos estornos de um mês, cada um pela própria data; os valores podem ser negativos. A conta liquidada e estornada no mesmo
 * mês vem com zeros: ela teve lançamento.
 */
data class SettledAmount(
    val month: YearMonth,
    val kind: TitleKind,
    val account: ChartAccountId,
    val principal: Money,
    val interest: Money,
    val fine: Money,
    val discount: Money,
)

/** O que o cliente pagou no mês, já com juros, multa, desconto e estornos: zero ou negativo, se os estornos alcançam o recebido. */
data class ReceivedAmount(val party: PartyId, val amount: Money)

/** O saldo em aberto dos títulos de uma natureza que vencem no mesmo dia. */
data class OutstandingAmount(val dueDate: LocalDate, val kind: TitleKind, val balance: Money)

/**
 * O que os relatórios somam dos títulos. O título aparece pela conta, pelo parceiro e pela competência que tem agora, e os períodos
 * incluem os dois extremos. Não confere permissão: quem pergunta já autorizou a própria consulta.
 *
 * Lê na transação de quem chama, e sem uma falha: os números de um relatório vêm de várias leituras e só combinam se forem do mesmo
 * instante. É quem abre a transação que garante isso, com `REPEATABLE_READ`.
 */
interface TitleReadings {
    /** Os títulos não cancelados, pela competência. */
    fun accrued(company: CompanyId, from: YearMonth, until: YearMonth): List<AccruedAmount>

    /** As liquidações e os estornos, inclusive os de um título cancelado depois: o dinheiro saiu e voltou. */
    fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount>

    /** Os [limit] maiores clientes do mês; o empate segue o id, para a lista não mudar de uma leitura para a outra. */
    fun received(company: CompanyId, month: YearMonth, limit: Int): List<ReceivedAmount>

    /** Saldos em aberto com vencimento até [until], inclusive os vencidos. */
    fun outstanding(company: CompanyId, until: LocalDate): List<OutstandingAmount>
}

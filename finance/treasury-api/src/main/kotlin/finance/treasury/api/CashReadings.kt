package finance.treasury.api

import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import java.time.LocalDate

/** O saldo de uma conta no fim de um dia. */
data class AccountBalance(val account: FinancialAccountSummary, val balance: Money)

/** O que entrou e o que saiu da empresa num dia, os dois positivos. */
data class DailyCash(val date: LocalDate, val inflow: Money, val outflow: Money)

/** O saldo inicial de uma conta, no dia dele. Negativo quando ela já devia. */
data class OpenedAccount(val date: LocalDate, val amount: Money)

/**
 * O que os relatórios somam do caixa. Os períodos incluem os dois extremos. Não confere permissão: quem pergunta já autorizou a própria
 * consulta.
 *
 * Lê na transação de quem chama, e sem uma falha: os números de um relatório vêm de várias leituras e só combinam se forem do mesmo
 * instante. É quem abre a transação que garante isso, com `REPEATABLE_READ`.
 */
interface CashReadings {
    /** O saldo no fim do dia [on], inclusive das inativas; a conta aberta depois dele fica fora. */
    fun balances(company: CompanyId, on: LocalDate): List<AccountBalance>

    /** Entradas e saídas por dia, sem transferências entre contas próprias; o estorno entra com o sentido contrário. */
    fun daily(company: CompanyId, from: LocalDate, until: LocalDate): List<DailyCash>

    /** Contas cujo saldo inicial tem data no período. */
    fun opened(company: CompanyId, from: LocalDate, until: LocalDate): List<OpenedAccount>
}

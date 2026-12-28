package finance.treasury.application

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.Permission
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.notFound
import finance.treasury.api.FinancialAccountId
import finance.treasury.domain.Position
import finance.treasury.domain.StatementPeriod
import finance.treasury.domain.runningBalance
import finance.treasury.domain.totalOf
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

/**
 * As contas e o extrato para a tela. A lista e as somas de uma consulta são do mesmo instante: com `REPEATABLE_READ`, o que outro
 * comando grava no meio dela não entra só numa das leituras.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class TreasuryQuery(
    private val authorizer: Authorizer,
    private val calendar: CompanyDirectory,
    private val accounts: AccountRepository,
    private val cash: CashRepository,
) {
    /** Todas as contas, com as inativas. Quem não vê os saldos recebe os nomes e os dados bancários. */
    fun accounts(actor: Actor, company: CompanyId): AccountsView {
        val sees = authorizer.scope(actor, Permission.TREASURY_OPEN, company).allowsField(Permission.TREASURY_BALANCES)
        val all = accounts.all(company)
        if (!sees) return AccountsView(all.map { FinancialAccountView.of(it, balance = null) }, total = null)
        val sums = cash.sums(company, calendar.today(company))
        val balances = all.associateWith { it.balance(sums[it.id] ?: Money.ZERO) }
        return AccountsView(balances.map { (account, balance) -> FinancialAccountView.of(account, balance) }, totalOf(balances.values))
    }

    /** O extrato, com a permissão dos saldos já conferida na concessão. O saldo corrente de cada página continua o da anterior. */
    fun statement(access: CompanyAccess, id: FinancialAccountId, search: StatementSearch): StatementView {
        val company = access.company
        val account = accounts.find(company, id) ?: notFound { ACCOUNT_MISSING }
        val period = StatementPeriod.of(search.from, search.until, calendar.today(company), account.opening)
        val start = period.after(search.after)
        fun balanceAt(position: Position) = account.balance(cash.sum(company, id, position))
        val previous = balanceAt(start)
        val page = cash.page(company, id, start, period.until)
        val balances = runningBalance(previous, page.items.map { it.movement })
        return StatementView(
            account = StatementAccountView.of(account),
            from = period.from,
            until = period.until,
            previous = previous,
            items = page.items.zip(balances, StatementLineView::of),
            next = page.next,
            closing = balanceAt(period.end),
        )
    }
}

/** O período pedido, com as datas que vierem; [after] é o cursor da página anterior. */
data class StatementSearch(val from: LocalDate?, val until: LocalDate?, val after: String?)

internal const val ACCOUNT_MISSING = "Conta não encontrada"

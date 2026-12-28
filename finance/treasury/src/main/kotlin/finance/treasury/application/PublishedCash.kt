package finance.treasury.application

import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.treasury.api.AccountBalance
import finance.treasury.api.CashReadings
import finance.treasury.api.DailyCash
import finance.treasury.api.OpenedAccount
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

/** As somas do caixa para os relatórios. `MANDATORY`: o instante das leituras é o da consulta que as pede, e nunca o de cada uma. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class PublishedCash(private val accounts: AccountRepository, private val cash: CashRepository) : CashReadings {
    override fun balances(company: CompanyId, on: LocalDate): List<AccountBalance> {
        val sums = cash.sums(company, on)
        return accounts.all(company).filter {
            it.opening.date <= on
        }.map { AccountBalance(it.summary, it.balance(sums[it.id] ?: Money.ZERO)) }
    }

    override fun daily(company: CompanyId, from: LocalDate, until: LocalDate): List<DailyCash> = cash.daily(company, from, until)

    override fun opened(company: CompanyId, from: LocalDate, until: LocalDate): List<OpenedAccount> =
        accounts.all(company).map { it.opening }.filter { it.date in from..until }.map { OpenedAccount(it.date, it.amount) }
}

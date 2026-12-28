package finance.treasury.application

import finance.access.api.CompanyDirectory
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.treasury.api.Cash
import finance.treasury.api.CashEntry
import finance.treasury.api.MovementId
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Movement
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

/**
 * O caixa para os outros contextos. `MANDATORY`: o lançamento vale com o comando de quem chama ou não vale, e nunca sozinho. Quem fez
 * está no histórico que esse comando grava.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class CashLedger(private val calendar: CompanyDirectory, private val accounts: AccountRepository, private val cash: CashRepository) : Cash {
    override fun record(company: CompanyId, entry: CashEntry) {
        val account = FinancialAccount.chosen(accounts.find(company, entry.account))
        cash.create(company, listOf(Movement.record(entry, account, calendar.today(company))))
    }

    override fun reverse(company: CompanyId, movement: MovementId, reversal: MovementId, date: LocalDate) {
        val original = cash.movement(company, movement) ?: notFound { "Movimento não encontrado" }
        val today = calendar.today(company)
        cash.create(company, listOf(original.movement.reverse(reversal, date, today, reversed = original.reversedBy != null)))
    }
}

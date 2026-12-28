package finance.treasury.application

import finance.shared.kernel.CompanyId
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import finance.treasury.api.FinancialAccounts
import org.springframework.stereotype.Service

/** As contas para os outros contextos. São poucas: a lista vem inteira. */
@Service
class PublishedAccounts(private val accounts: AccountRepository) : FinancialAccounts {
    override fun summaries(company: CompanyId, ids: Set<FinancialAccountId>) = accounts.all(company).filter { it.id in ids }
        .associate { it.id to FinancialAccountSummary(it.id, it.details.name.text, it.active) }
}

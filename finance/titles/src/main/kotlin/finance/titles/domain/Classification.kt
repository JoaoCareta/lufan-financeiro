package finance.titles.domain

import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.parties.api.PartyRole
import finance.parties.api.PartySummary
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNotNull
import finance.titles.api.TitleKind

/** De quem é o título e em que conta do plano ele entra. */
object Classification {
    /**
     * Confere os [details] com o parceiro e a conta que eles citam, lidos na empresa: nulo é o que não existe nela. [prior] é o título
     * antes da edição: o que ele já citava continua aceito, mesmo inativo.
     */
    fun require(kind: TitleKind, details: TitleDetails, party: PartySummary?, account: ChartAccountSummary?, prior: TitleDetails?) {
        if (details.party == null) {
            ensure(kind == TitleKind.PAYABLE) { NO_CUSTOMER }
        } else if (details.party != prior?.party) {
            requireParty(kind, party)
        }
        if (details.account != prior?.account) requireAccount(kind, account)
    }

    private fun requireParty(kind: TitleKind, party: PartySummary?) {
        val chosen = ensureNotNull(party?.takeIf { it.active }) { "Escolha um parceiro ativo" }
        when (kind) {
            TitleKind.RECEIVABLE -> ensure(PartyRole.CUSTOMER in chosen.roles) { NO_CUSTOMER }

            TitleKind.PAYABLE -> ensure(PartyRole.SUPPLIER in chosen.roles || PartyRole.EMPLOYEE in chosen.roles) {
                "Escolha um parceiro que seja fornecedor ou colaborador"
            }
        }
    }

    private fun requireAccount(kind: TitleKind, account: ChartAccountSummary?) {
        val chosen = ensureNotNull(account?.takeIf { it.usable }) { "Escolha uma conta ativa do plano" }
        when (kind) {
            TitleKind.RECEIVABLE -> ensure(chosen.nature == Nature.REVENUE) { "Escolha uma conta de receita" }
            TitleKind.PAYABLE -> ensure(chosen.nature == Nature.EXPENSE) { "Escolha uma conta de despesa" }
        }
    }

    private const val NO_CUSTOMER = "Escolha um cliente"
}

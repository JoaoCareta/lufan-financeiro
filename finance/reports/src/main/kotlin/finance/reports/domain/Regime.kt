package finance.reports.domain

import finance.shared.kernel.Keyed
import finance.shared.kernel.ensureNotNull
import finance.shared.kernel.keyed

/** Como o relatório conta: pelo mês a que o título pertence (competência) ou pelo dia em que o dinheiro se moveu (caixa). */
enum class Regime(override val key: String) : Keyed {
    ACCRUAL("accrual"),
    CASH("cash"),
    ;

    override fun toString() = key

    companion object {
        /** O regime de chave [key]; sem ela, competência. */
        fun of(key: String?): Regime = if (key == null) ACCRUAL else ensureNotNull(keyed<Regime>(key)) { "Regime desconhecido" }
    }
}

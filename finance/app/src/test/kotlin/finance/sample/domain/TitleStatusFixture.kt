package finance.sample.domain

import finance.shared.kernel.Keyed

/** Exemplo ruim do `HarnessSelfTest`: o vencido como estado do título, no nome inteiro e no fim dele. */
enum class TitleStatusFixture(override val key: String) : Keyed {
    OPEN("open"),
    OVERDUE("due"),
    CLOSED_LATE("closed"),
}

/** Exemplo bom: a multa por atraso é uma parte do valor pago, e não o estado do título. */
enum class SettlementPartFixture(override val key: String) : Keyed { LATE_FEE("late_fee"), }

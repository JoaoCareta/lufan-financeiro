package finance.access.api

import finance.shared.kernel.Keyed

/**
 * Permissão do catálogo: ação de um módulo (`<módulo>.<ação>`) ou campo protegido (`<módulo>.data.<campo>`).
 * A chave é o texto gravado nas regras das pessoas e nos perfis e enviado à interface; no código, só a constante.
 */
enum class Permission(override val key: String) : Keyed {
    PARTIES_OPEN("parties.open"),
    PARTIES_WRITE("parties.write"),

    /** CPF ou CNPJ, e-mail, telefone e endereço do parceiro. */
    PARTIES_CONTACTS("parties.data.contacts"),

    CHART_OPEN("chart.open"),
    CHART_WRITE("chart.write"),
    TREASURY_OPEN("treasury.open"),
    TREASURY_WRITE("treasury.write"),
    TREASURY_TRANSFER("treasury.transfer"),

    /** O saldo inicial e o atual de cada conta, o total e o extrato. */
    TREASURY_BALANCES("treasury.data.balances"),

    PAYABLES_OPEN("payables.open"),
    PAYABLES_WRITE("payables.write"),
    PAYABLES_SETTLE("payables.settle"),
    RECEIVABLES_OPEN("receivables.open"),
    RECEIVABLES_WRITE("receivables.write"),
    RECEIVABLES_SETTLE("receivables.settle"),

    /** Os relatórios, com os totais dos títulos mesmo para quem não consulta as contas a pagar nem as a receber. */
    REPORTS_OPEN("reports.open"),

    ADMIN_OPEN("admin.open"),
    ;

    /** Módulo dono da chave (`parties`, `chart`, `treasury`, `payables`, `receivables`, `reports`, `admin`). */
    val module: String get() = key.substringBefore('.')

    override fun toString() = key
}

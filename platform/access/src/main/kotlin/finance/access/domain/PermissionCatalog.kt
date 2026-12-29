package finance.access.domain

import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.shared.kernel.Text

/** Permissão com o nome da tela. [requires]: as do mesmo módulo que ela exige para valer, que a tela marca junto. */
data class PermissionOption(val key: Permission, val label: String, val requires: List<Permission> = emptyList())

/** Módulo do catálogo: a primeira ação é a consulta; [fields] são os campos protegidos dos registros dele. */
data class PermissionModule(val id: String, val name: String, val actions: List<PermissionOption>, val fields: List<PermissionOption>)

/**
 * As permissões que a administração concede. Num módulo, toda ação e todo campo exigem a consulta; a ação que grava o
 * registro completo exige também os campos dele, porque quem não vê um campo o apagaria ao salvar.
 */
object PermissionCatalog {
    val modules = listOf(
        PermissionModule(
            Permission.PARTIES_OPEN.module,
            "Parceiros",
            actions = listOf(
                PermissionOption(Permission.PARTIES_OPEN, "Consultar"),
                PermissionOption(
                    Permission.PARTIES_WRITE,
                    "Cadastrar e alterar",
                    requires = listOf(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS),
                ),
            ),
            fields = listOf(
                PermissionOption(Permission.PARTIES_CONTACTS, "Documentos e contatos", requires = listOf(Permission.PARTIES_OPEN)),
            ),
        ),
        PermissionModule(
            Permission.CHART_OPEN.module,
            "Plano de contas",
            actions = listOf(
                PermissionOption(Permission.CHART_OPEN, "Consultar"),
                PermissionOption(Permission.CHART_WRITE, "Cadastrar e alterar", requires = listOf(Permission.CHART_OPEN)),
            ),
            fields = emptyList(),
        ),
        PermissionModule(
            Permission.TREASURY_OPEN.module,
            "Tesouraria",
            actions = listOf(
                PermissionOption(Permission.TREASURY_OPEN, "Consultar"),
                PermissionOption(
                    Permission.TREASURY_WRITE,
                    "Cadastrar e alterar contas",
                    requires = listOf(Permission.TREASURY_OPEN, Permission.TREASURY_BALANCES),
                ),
                PermissionOption(
                    Permission.TREASURY_TRANSFER,
                    "Transferir e estornar",
                    requires = listOf(Permission.TREASURY_OPEN, Permission.TREASURY_BALANCES),
                ),
            ),
            fields = listOf(
                PermissionOption(Permission.TREASURY_BALANCES, "Saldos e extrato", requires = listOf(Permission.TREASURY_OPEN)),
            ),
        ),
        titles("Contas a pagar", Permission.PAYABLES_OPEN, Permission.PAYABLES_WRITE, Permission.PAYABLES_SETTLE),
        titles("Contas a receber", Permission.RECEIVABLES_OPEN, Permission.RECEIVABLES_WRITE, Permission.RECEIVABLES_SETTLE),
        PermissionModule(
            Permission.REPORTS_OPEN.module,
            "Gestão",
            // O rótulo diz o que ela mostra além do próprio módulo: os totais dos títulos, sem a permissão deles.
            actions = listOf(
                PermissionOption(Permission.REPORTS_OPEN, "Consultar os relatórios e os totais de contas a pagar e a receber"),
            ),
            fields = emptyList(),
        ),
        PermissionModule(
            Permission.ADMIN_OPEN.module,
            "Permissões",
            // O administrador alcança tudo: pessoas, perfis e o papel de administrador não têm chave própria.
            actions = listOf(PermissionOption(Permission.ADMIN_OPEN, "Administrar pessoas")),
            fields = emptyList(),
        ),
    )

    /** As duas naturezas de título têm as mesmas ações, cada uma no próprio módulo: quem paga pode não ver o que se recebe. */
    private fun titles(name: String, open: Permission, write: Permission, settle: Permission) = PermissionModule(
        open.module,
        name,
        actions = listOf(
            PermissionOption(open, "Consultar"),
            PermissionOption(write, "Lançar, alterar e cancelar", requires = listOf(open)),
            PermissionOption(settle, "Liquidar e estornar", requires = listOf(open)),
        ),
        fields = emptyList(),
    )

    private val options = modules.flatMap { it.actions + it.fields }.associateBy { it.key.key }

    val keys: Set<String> = options.keys

    fun requires(key: String): List<Permission> = options[key]?.requires.orEmpty()

    /** O que um registro completo do [module] mostra: a consulta e todos os campos. A administração só tem a própria chave. */
    fun wholeRecord(module: CompanyModule): List<Permission> {
        val shown = named(if (module == CompanyModule.ADMINISTRATION) Permission.ADMIN_OPEN.module else module.key)
        return (shown.actions.take(1) + shown.fields).map { it.key }
    }

    /** O que a permissão [key] exige e [granted] não concede. */
    fun missing(key: String, granted: (String) -> Boolean): List<Permission> = requires(key).filterNot { granted(it.key) }

    /** A recusa da permissão [key] concedida sem tudo o que ela exige: diz o que marcar, pelo nome da tela. */
    fun requirement(key: String, granted: (String) -> Boolean): String {
        val missing = Text.series(missing(key, granted).map { label(it.key) })
        return "Marque $missing em ${named(key.substringBefore('.')).name} para ${label(key)}"
    }

    private fun named(id: String) = modules.single { it.id == id }

    private fun label(key: String) = options.getValue(key).label
}

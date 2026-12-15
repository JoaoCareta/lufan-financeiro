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
            Permission.ADMIN_OPEN.module,
            "Permissões",
            // O administrador alcança tudo: pessoas, perfis e o papel de administrador não têm chave própria.
            actions = listOf(PermissionOption(Permission.ADMIN_OPEN, "Administrar usuários")),
            fields = emptyList(),
        ),
    )

    private val options = modules.flatMap { it.actions + it.fields }.associateBy { it.key.key }

    val keys: Set<String> = options.keys

    fun requires(key: String): List<Permission> = options[key]?.requires.orEmpty()

    /** O que um registro completo do [module] mostra: a consulta e todos os campos. A administração só tem a própria chave. */
    fun wholeRecord(module: CompanyModule): List<Permission> {
        val shown = named(if (module == CompanyModule.ADMINISTRATION) Permission.ADMIN_OPEN.module else module.key)
        return (shown.actions.take(1) + shown.fields).map { it.key }
    }

    /** A recusa da permissão [key] concedida sem o que ela exige, com o nome do que falta, ou nula quando nada falta. */
    fun unmet(key: String, granted: (String) -> Boolean): String? {
        val missing = requires(key).filterNot { granted(it.key) }.map { label(it.key) }
        if (missing.isEmpty()) return null
        return "Marque ${Text.series(missing)} em ${named(key.substringBefore('.')).name} para ${label(key)}"
    }

    private fun named(id: String) = modules.single { it.id == id }

    private fun label(key: String) = options.getValue(key).label
}

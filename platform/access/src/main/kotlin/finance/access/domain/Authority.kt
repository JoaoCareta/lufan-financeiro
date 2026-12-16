package finance.access.domain

import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.api.RecordScope
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Shown
import java.util.UUID

/**
 * Resumo de um módulo para o cadastro da pessoa: as ações que valem, ou nenhuma; o texto é escrito na web. A tela sabe se há
 * acesso por [granted], sem comparar o texto.
 */
data class EffectiveModule(val moduleId: String, val access: Shown.Granted) {
    val granted get() = access.actions.isNotEmpty()
}

/**
 * O que uma conta alcança numa empresa.
 * - O administrador alcança tudo, e só ele alcança a administração.
 * - Para os demais, a regra pessoal ([personal]) vence o perfil ([profile], as chaves dele), para permitir e para negar.
 * - Uma permissão só vale junto com as que ela exige no [PermissionCatalog]: sem a consulta do módulo, nada dele vale.
 */
data class Authority(
    val accountId: UUID,
    val group: GroupId,
    val administrator: Boolean,
    val personal: List<PersonRule>,
    val profile: Set<String>,
) {
    private val granted = grants(personal, profile)

    private fun reaches(key: String) = administrator || (!isAdministration(key) && granted(key))

    private fun holds(key: String) = reaches(key) && PermissionCatalog.requires(key).all { reaches(it.key) }

    fun scope(action: Permission): RecordScope =
        RecordScope(group, holds(action.key)) { field -> field.startsWith("${action.module}.data.") && holds(field) }

    /** As permissões anunciadas à interface: só as que valem, inclusive os campos protegidos. */
    fun advertised(): List<Permission> = Permission.entries.filter { holds(it.key) }

    /** A primeira das [actions] que não vale, ou nula quando todas valem. Uma rota não pode exigir nenhuma. */
    fun denied(actions: List<Permission>): Permission? {
        check(actions.isNotEmpty()) { "Rota sem ação" }
        return actions.firstOrNull { !holds(it.key) }
    }

    /** O que o cadastro mostra por módulo, com os rótulos das ações que a pessoa usa. */
    fun summary(): List<EffectiveModule> = PermissionCatalog.modules.map { module ->
        EffectiveModule(module.id, Shown.Granted(module.actions.filter { holds(it.key.key) }.map { it.label }))
    }

    /**
     * A primeira permissão que falta para uma rota que devolve registros completos do [module], ou nula quando a conta passa.
     * Sem módulo declarado, a rota falha fechada: é a marca que falta no controller, não uma negativa de acesso.
     */
    fun wholeRecordsDenial(module: CompanyModule?): Permission? =
        denied(PermissionCatalog.wholeRecord(module ?: throw DomainError.Forbidden()))
}

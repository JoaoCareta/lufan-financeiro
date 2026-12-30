package finance.access.domain

import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import java.util.UUID

private const val DESCRIPTION_MAX = 255

/** Perfil enviado pela administração, inteiro: permissões nomeadas e reaproveitáveis, que valem na empresa. */
data class ProfileInput(val name: String, val description: String, val rights: Set<String>) {
    val trimmedName get() = Text.clean(name)
    val trimmedDescription get() = Text.clean(description)

    fun validate() {
        ensure(trimmedName.length in 1..RECORD_NAME_MAX && trimmedDescription.length <= DESCRIPTION_MAX) { "Nome ou descrição inválida" }
        ensure(rights.isNotEmpty()) { "Marque ao menos um acesso" }
        rights.forEach(::validatePermissionKey)
        validateRequirements({ it in rights })
    }

    /** Dois perfis da empresa não têm o mesmo nome, sem contar caixa, acento nem espaço nas pontas. */
    fun requireFreeName(id: UUID, profiles: List<AdminProfile>) {
        val key = Text.key(trimmedName)
        ensureNoConflict(profiles.none { it.id != id && Text.key(it.name) == key }) { "Já existe um perfil com esse nome" }
    }

    fun rules() = asRules(rights)
}

data class AdminProfile(
    val id: UUID,
    val name: String,
    val description: String,
    val rights: Set<String>,
    val revision: Int,
    /** Quantas pessoas ativas usam o perfil. */
    val members: Int = 0,
) {
    /** Uma criação repetida com os mesmos dados devolve o perfil já criado, desde que ele ainda não tenha sido editado. */
    fun replays(input: ProfileInput) = revision == 1 && replaysEdit(input)

    /** O perfil já é o que a edição pede. */
    fun replaysEdit(input: ProfileInput) = name == input.trimmedName && description == input.trimmedDescription && rights == input.rights

    fun rules() = asRules(rights)
}

/** O que a gravação deixa no histórico: cada direito que muda e, por último, a própria operação. Sem [prior], o perfil é novo. */
fun profileHistory(prior: AdminProfile?, input: ProfileInput): List<AccessChange> = ruleHistory(prior?.rules().orEmpty(), input.rules()) +
    AccessChange(if (prior == null) AuditAction.PROFILE_CREATE else AuditAction.PROFILE_UPDATE)

/** Os direitos de um perfil como regras, para o histórico registrar cada chave que muda ([ruleChanges]). */
private fun asRules(rights: Set<String>) = rights.map { PersonRule(it, Decision.ALLOW) }

/**
 * O que a tela de administração lê de uma vez; as pessoas vêm à parte, numa lista paginada. O [peopleSource] diz se os dados de
 * login se cadastram aqui.
 */
data class DirectoryView(val modules: List<PermissionModule>, val profiles: List<AdminProfile>, val peopleSource: PeopleSource)

package finance.access.domain

import finance.access.api.Permission
import finance.shared.kernel.Keyed
import finance.shared.kernel.ensure

/** Regra pessoal: permite ou nega uma permissão na empresa. */
data class PersonRule(val key: String, val decision: Decision)

enum class Decision(override val key: String) : Keyed {
    ALLOW("allow"),
    DENY("deny"),
    ;

    override fun toString() = key
}

/** O que as regras pessoais e as chaves do perfil concedem juntas: a regra decide e, sem ela, vale o perfil. */
fun grants(rules: List<PersonRule>, profile: Set<String>): (String) -> Boolean = { key ->
    rules.find { it.key == key }?.let { it.decision == Decision.ALLOW } ?: (key in profile)
}

/** A administração só vem do papel de administrador, nunca de perfil ou de regra. */
internal fun isAdministration(key: String) = key.substringBefore('.') == Permission.ADMIN_OPEN.module

fun validatePermissionKey(key: String) = ensure(key in PermissionCatalog.keys && !isAdministration(key)) { "Permissão inválida" }

fun validateRules(rules: List<PersonRule>) {
    ensure(rules.distinctBy { it.key }.size == rules.size) { "Regra repetida" }
    for (rule in rules) validatePermissionKey(rule.key)
}

/**
 * Cada permissão concedida vem com as que ela exige; sem elas, não valeria para ninguém, e a recusa diz o que marcar. A falta
 * que já existia em [before], como a de quem usa um perfil que encolheu, não é desta gravação e não a impede.
 */
fun validateRequirements(granted: (String) -> Boolean, before: (String) -> Boolean = { false }) {
    val refusal = (unmet(granted) - unmet(before).toSet()).firstOrNull()
    ensure(refusal == null) { refusal.orEmpty() }
}

private fun unmet(granted: (String) -> Boolean) = PermissionCatalog.keys.filter(granted).mapNotNull { PermissionCatalog.unmet(it, granted) }

/** Mudanças de regra para a auditoria: cada chave alterada com a decisão anterior e a nova (`inherit` quando ausente). */
fun ruleChanges(before: List<PersonRule>, after: List<PersonRule>): List<Pair<String, String>> {
    val previous = before.associate { it.key to it.decision }
    val next = after.associate { it.key to it.decision }
    return (previous.keys + next.keys).filter { previous[it] != next[it] }
        .map { it to "${previous[it] ?: "inherit"} → ${next[it] ?: "inherit"}" }
}

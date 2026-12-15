package finance.access.domain

import finance.shared.kernel.GroupId
import finance.shared.kernel.Login
import finance.shared.kernel.Shown
import finance.shared.kernel.Text
import finance.shared.kernel.conflict
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import java.time.Instant
import java.util.UUID

private const val RECORD_NAME_MAX = 128
private const val EMAIL_MAX = 254
private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
private const val PASSWORD_MIN = 12
private const val PASSWORD_MAX = 128
private const val DESCRIPTION_MAX = 255

/**
 * Id de uma pessoa nova, gerado no servidor. A chave enviada pela tela só serve para reconhecer o reenvio dentro do mesmo
 * grupo: em outro grupo ela gera outro id, então não revela se a pessoa existe lá.
 */
fun personId(group: GroupId, requestKey: UUID): UUID = UUID.nameUUIDFromBytes("person:${group.value}:$requestKey".toByteArray())

/**
 * Cadastro de pessoa enviado pela administração. `login` nulo numa edição mantém o login atual. Não é `data class`, para que a
 * senha temporária não saia no `toString`.
 */
class PersonInput(
    val name: String,
    val login: String? = null,
    val administrator: Boolean = false,
    val rules: List<PersonRule> = emptyList(),
    val revision: Int? = null,
    val id: UUID? = null,
    val temporaryPassword: String? = null,
    val profileId: UUID? = null,
    val email: String? = null,
) {
    val trimmedName get() = Text.clean(name)
    val trimmedLogin get() = login?.trim().orEmpty()

    /** Nulo numa edição mantém o e-mail atual; vazio o apaga. */
    val trimmedEmail get() = email?.trim()

    fun validate() {
        ensure(temporaryPassword == null || temporaryPassword.length in PASSWORD_MIN..PASSWORD_MAX) {
            "Use de $PASSWORD_MIN a $PASSWORD_MAX caracteres na senha temporária"
        }
        requirePasswordApartFrom(trimmedLogin, temporaryPassword)
        ensure(trimmedName.length in 1..RECORD_NAME_MAX) { "Nome inválido" }
        ensure(trimmedLogin.isEmpty() || Login.valid(trimmedLogin)) {
            "Use no login de ${Login.MIN} a ${Login.MAX} letras minúsculas sem acento, números, ponto, hífen ou sublinhado"
        }
        val email = trimmedEmail
        ensure(email.isNullOrEmpty() || (email.length <= EMAIL_MAX && EMAIL.matches(email))) { "E-mail inválido" }
        validateRules(rules)
    }

    /**
     * As regras, junto com as chaves do [profile] escolhido, vêm com o que exigem ([validateRequirements]); [before] é o que
     * valia antes da gravação. O administrador alcança tudo: as regras dele não pedem nada.
     */
    fun validateRequirements(profile: Set<String>, before: (String) -> Boolean = { false }) {
        if (!administrator) validateRequirements(grants(rules, profile), before)
    }

    /** Uma conta nova nasce com login e senha temporária. */
    fun requireCredentials() = ensure(trimmedLogin.isNotEmpty() && temporaryPassword != null) {
        "Informe um login e uma senha temporária entre $PASSWORD_MIN e $PASSWORD_MAX caracteres"
    }
}

/**
 * O diretório recusa a senha igual ao login sem dizer o motivo; a recusa nasce aqui, com ele. A comparação ignora a caixa,
 * como o login, que é sempre minúsculo.
 */
fun requirePasswordApartFrom(login: String, password: String?) =
    ensure(password == null || !password.equals(login, ignoreCase = true)) { "Use uma senha temporária diferente do login" }

data class AdminPerson(
    val id: UUID,
    val name: String,
    val login: String,
    val administrator: Boolean,
    val revision: Int,
    val rules: List<PersonRule>,
    val effective: List<EffectiveModule>,
    val profileId: UUID? = null,
    val email: String = "",
) {
    /** Uma criação repetida com os mesmos dados devolve a pessoa já criada, desde que ela ainda não tenha sido editada. */
    fun replays(input: PersonInput) = revision == 1 && name == input.trimmedName && login == input.trimmedLogin &&
        administrator == input.administrator && rules.toSet() == input.rules.toSet() && profileId == input.profileId &&
        email == input.trimmedEmail.orEmpty()
}

/** Linha da lista paginada de pessoas; o cadastro com o acesso efetivo vem de `people/{id}`. */
data class PersonEntry(val id: UUID, val name: String, val login: String, val administrator: Boolean, val profileId: UUID?)

/** Nome, login, revisão e e-mail de uma conta na empresa. */
data class PersonRecord(val name: String, val login: String, val revision: Int, val email: String = "")

/**
 * O que a edição muda no cadastro, para o histórico: `chave=antes → depois;...`, só o que mudou, na ordem nome, login, e-mail,
 * perfil e administrador. O `%` e o `;` do texto vêm codificados; o perfil vai pelo id (`-` sem perfil), e a tela põe o nome.
 * Login em branco e e-mail nulo mantêm os atuais. Vazio quando o cadastro não mudou (só as regras, que têm linhas próprias).
 */
fun personChanges(prior: AdminPerson, input: PersonInput): String = listOf(
    Triple("name", prior.name, input.trimmedName),
    Triple("login", prior.login, input.trimmedLogin.ifEmpty { prior.login }),
    Triple("email", prior.email, input.trimmedEmail ?: prior.email),
    Triple("profile", prior.profileId?.toString() ?: "-", input.profileId?.toString() ?: "-"),
    Triple("administrator", prior.administrator.toString(), input.administrator.toString()),
).filter { (_, before, after) -> before != after }
    .joinToString(";") { (key, before, after) -> "$key=${encoded(before)} → ${encoded(after)}" }

private fun encoded(text: String) = text.replace("%", "%25").replace(";", "%3B")

/** Perfil enviado pela administração: permissões nomeadas e reaproveitáveis, que valem na empresa. */
data class ProfileInput(
    val name: String,
    val description: String = "",
    val rights: Set<String> = emptySet(),
    val revision: Int? = null,
    val id: UUID? = null,
) {
    val trimmedName get() = name.trim()
    val trimmedDescription get() = description.trim()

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
    fun replays(input: ProfileInput) =
        revision == 1 && name == input.trimmedName && description == input.trimmedDescription && rights == input.rights

    fun rules() = asRules(rights)
}

/** Os direitos de um perfil como regras, para o histórico registrar cada chave que muda ([ruleChanges]). */
private fun asRules(rights: Set<String>) = rights.map { PersonRule(it, Decision.ALLOW) }

/** O que a tela de administração lê de uma vez; as pessoas vêm à parte, numa lista paginada. */
data class DirectoryView(val modules: List<PermissionModule>, val profiles: List<AdminProfile>)

/** Linha do histórico de acessos. Negativas repetidas no mesmo minuto somam em [occurrences] até [lastAt]. */
data class AuditEntry(
    val id: Long,
    val at: Instant,
    /** Quem fez, com "(Removido)" quando a conta já foi removida. */
    val actorName: Shown.Account?,
    val action: String,
    val target: String,
    val result: String,
    val reason: String,
    val ip: String?,
    val occurrences: Int,
    val lastAt: Instant?,
)

/**
 * Página do histórico, da mais recente para a mais antiga; [next] pede a seguinte. [names] dá o nome das pessoas que o alvo
 * ou o motivo citam pelo id, inclusive as removidas, e o dos perfis já excluídos, que a tela não acha mais no diretório.
 */
data class AuditPage(val entries: List<AuditEntry>, val next: Long?, val names: Map<String, Shown> = emptyMap())

private val CITED_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/** Os ids citados no alvo e no motivo das [entries]. */
fun citedIds(entries: List<AuditEntry>): Set<UUID> =
    entries.flatMap { entry -> CITED_ID.findAll(entry.target + " " + entry.reason).map { UUID.fromString(it.value) } }.toSet()

/** Toda edição informa a revisão que a pessoa leu; uma revisão diferente indica edição concorrente. */
fun requireRevision(actual: Int, expected: Int?) {
    if (actual != expected) staleRecord()
}

fun staleRecord(): Nothing = conflict("O cadastro foi alterado. Atualize a página.")

/**
 * Criação com id escolhido pelo cliente: a repetição dos mesmos dados devolve o gravado ([existing], desta empresa). O id em
 * uso com outro conteúdo, nesta ou em outra empresa ([taken]), recusa como cadastro alterado, sem dizer onde ele existe.
 */
fun <T : Any> replayedCreation(existing: T?, taken: Boolean, replays: (T) -> Boolean): T? {
    if (existing != null && replays(existing)) return existing
    if (taken) staleRecord()
    return null
}

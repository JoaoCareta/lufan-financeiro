package finance.access.domain

import finance.shared.kernel.GroupId
import finance.shared.kernel.Login
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import java.util.UUID

private const val EMAIL_MAX = 254
private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
private const val PASSWORD_MIN = 12
private const val PASSWORD_MAX = 128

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
    val trimmedEmail get() = email?.let(Text::clean)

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

/** O cadastro gravado de uma pessoa na empresa; o que ela alcança vem da [Authority] dela. */
data class PersonRecord(val id: UUID, val name: String, val login: String, val email: String, val profileId: UUID?, val revision: Int) {
    fun withAccess(access: Authority) =
        AdminPerson(id, name, login, access.administrator, revision, access.personal, access.summary(), profileId, email)
}

/**
 * O que a gravação deixa no histórico: a senha redefinida, o perfil, cada regra e o papel de administrador que mudam e, por
 * último, a própria operação. Sem [prior], a pessoa é nova.
 */
fun personHistory(prior: AdminPerson?, input: PersonInput): List<AccessChange> = buildList {
    if (prior != null && input.temporaryPassword != null) add(AccessChange(AuditAction.ACCOUNT_PASSWORD_RESET))
    if (prior?.profileId != input.profileId) {
        add(AccessChange(AuditAction.ACCESS_PROFILE, "${shown(prior?.profileId)} → ${shown(input.profileId)}"))
    }
    addAll(ruleHistory(prior?.rules.orEmpty(), input.rules))
    if ((prior?.administrator == true) != input.administrator) {
        add(AccessChange(if (input.administrator) AuditAction.ADMIN_GRANT else AuditAction.ADMIN_REVOKE))
    }
    add(
        if (prior == null) {
            AccessChange(AuditAction.ACCOUNT_CREATE)
        } else {
            AccessChange(AuditAction.ACCOUNT_UPDATE, changed(accountFields(prior, input) + policyFields(prior, input)))
        },
    )
}

/**
 * O que a mesma edição deixa no histórico das outras empresas da pessoa: só o que é da conta (nome, login, e-mail e senha), que
 * vale em todas. Vazio quando a edição só mexeu no acesso desta empresa.
 */
fun identityHistory(prior: AdminPerson, input: PersonInput): List<AccessChange> = listOfNotNull(
    input.temporaryPassword?.let { AccessChange(AuditAction.ACCOUNT_PASSWORD_RESET) },
    changed(accountFields(prior, input)).ifEmpty { null }?.let { AccessChange(AuditAction.ACCOUNT_UPDATE, it) },
)

private fun shown(profile: UUID?) = profile?.toString() ?: "-"

/** Um dado do cadastro no histórico: a chave, o valor de antes e o de depois. */
private typealias Field = Triple<String, String, String>

/** Login em branco e e-mail nulo mantêm os atuais. */
private fun accountFields(prior: AdminPerson, input: PersonInput) = listOf(
    Field("name", prior.name, input.trimmedName),
    Field("login", prior.login, input.trimmedLogin.ifEmpty { prior.login }),
    Field("email", prior.email, input.trimmedEmail ?: prior.email),
)

/** O perfil vai pelo id (`-` sem perfil), e a tela põe o nome. */
private fun policyFields(prior: AdminPerson, input: PersonInput) = listOf(
    Field("profile", shown(prior.profileId), shown(input.profileId)),
    Field("administrator", prior.administrator.toString(), input.administrator.toString()),
)

/**
 * `chave=antes → depois;...` dos [fields] que mudaram, com o `%` e o `;` do texto codificados. Vazio quando nenhum mudou: as
 * regras têm linhas próprias.
 */
private fun changed(fields: List<Field>): String = fields.filter { (_, before, after) -> before != after }
    .joinToString(";") { (key, before, after) -> "$key=${encoded(before)} → ${encoded(after)}" }

private fun encoded(text: String) = text.replace("%", "%25").replace(";", "%3B")

package finance.access.domain

import finance.shared.kernel.Email
import finance.shared.kernel.Keyed
import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import finance.shared.kernel.ensureNoConflict
import finance.shared.kernel.notFound

/** Onde as pessoas do cliente são cadastradas, com o login delas: aqui ([OWN]) ou no ERP com que ele divide o login ([SHARED]). */
enum class PeopleSource(override val key: String) : Keyed {
    OWN("own"),
    SHARED("shared"),
    ;

    override fun toString() = key

    /** Confere o cadastro novo. A pessoa do ERP entra só pelo login: a senha é recusada, e o nome e o e-mail enviados não valem. */
    fun validateNew(input: PersonInput) {
        if (this == SHARED) {
            ensure(input.temporaryPassword == null) { "Esta pessoa é cadastrada no ERP; informe só o login" }
            input.validateLogin()
            validateRules(input.rules)
        } else {
            input.validate()
            input.requirePassword()
        }
    }

    /** Se o cadastro novo já criou a pessoa [prior]: a do ERP não se compara pelo nome nem pelo e-mail, que não são do pedido. */
    fun replays(prior: AdminPerson, input: PersonInput) =
        prior.replays(if (this == SHARED) input.identified(prior.name, prior.email) else input)

    /** Os dados de login se gravam onde a pessoa é cadastrada, e só lá. */
    fun requireOwnLogins() = ensureNoConflict(this == OWN) { "Os dados de login são mantidos no ERP" }
}

/** Quem tem um login ativo no diretório de identidades, como está lá. */
data class DirectoryPerson(val subject: String, val login: String, val name: String, val email: String)

fun requireSignedUp(person: DirectoryPerson?): DirectoryPerson = person ?: notFound { "Login não encontrado no ERP" }

/**
 * O cadastro de quem já tem login no ERP, com o nome e o e-mail de lá; quem não tem nome lá aparece pelo login. O que não vale
 * aqui só se corrige lá, e a recusa diz isso: quem inclui não digitou nenhum dos dois.
 */
fun PersonInput.linkedTo(person: DirectoryPerson): PersonInput {
    val linked = identified(Text.clean(person.name).ifEmpty { person.login }, person.email)
    ensure(linked.trimmedName.length <= RECORD_NAME_MAX) {
        "O nome deste login no ERP passa de $RECORD_NAME_MAX caracteres; corrija no ERP"
    }
    ensure(linked.trimmedEmail.isEmpty() || Email.valid(linked.trimmedEmail)) { "O e-mail deste login no ERP não é válido; corrija no ERP" }
    return linked
}

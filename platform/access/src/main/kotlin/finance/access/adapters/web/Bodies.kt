package finance.access.adapters.web

import com.fasterxml.jackson.annotation.JsonProperty
import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.access.domain.ProfileInput
import java.util.UUID

/*
 * A edição leva o cadastro inteiro, com a revisão lida. O campo que falta é recusado: gravar a falta tiraria da pessoa o perfil, as
 * regras ou o papel. Os corpos da pessoa não são `data class`, para que a senha temporária não saia no `toString`.
 */

/** Corpo do cadastro de pessoa. O [id] é a chave do envio: a repetição do mesmo pedido leva a mesma. */
class NewPerson(
    val id: UUID?,
    val name: String,
    val login: String,
    val temporaryPassword: String,
    val email: String = "",
    val administrator: Boolean = false,
    val profileId: UUID?,
    val rules: List<PersonRule> = emptyList(),
) {
    fun input() = PersonInput(
        name,
        login,
        administrator,
        rules,
        id = id,
        temporaryPassword = temporaryPassword,
        profileId = profileId,
        email = email,
    )
}

/** Corpo da edição de pessoa: sem [temporaryPassword], a senha continua a mesma. */
class EditedPerson(
    val name: String,
    val login: String,
    val email: String,
    @param:JsonProperty(required = true) val temporaryPassword: String?,
    val administrator: Boolean,
    @param:JsonProperty(required = true) val profileId: UUID?,
    val rules: List<PersonRule>,
    val revision: Int,
) {
    fun input() = PersonInput(
        name,
        login,
        administrator,
        rules,
        revision,
        temporaryPassword = temporaryPassword,
        profileId = profileId,
        email = email,
    )
}

/** Corpo do cadastro de perfil. O [id] é a chave do envio, e o id do perfil novo. */
data class NewProfile(val id: UUID?, val name: String, val description: String = "", val rights: Set<String>) {
    fun input() = ProfileInput(name, description, rights, id = id)
}

data class EditedProfile(val name: String, val description: String, val rights: Set<String>, val revision: Int) {
    fun input() = ProfileInput(name, description, rights, revision)
}

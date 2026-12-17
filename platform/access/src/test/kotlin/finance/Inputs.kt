package finance

import finance.access.domain.PersonInput
import finance.access.domain.PersonRule
import finance.access.domain.ProfileInput
import java.util.UUID

/** O cadastro de pessoa de um teste, com só o que ele diz. Os padrões moram aqui: no código de produção, todo campo é dado. */
fun personInput(
    name: String,
    login: String,
    administrator: Boolean = false,
    rules: List<PersonRule> = emptyList(),
    temporaryPassword: String? = null,
    profileId: UUID? = null,
    email: String = "",
) = PersonInput(name, login, administrator, rules, temporaryPassword, profileId, email)

fun profileInput(name: String, description: String = "", rights: Set<String> = emptySet()) = ProfileInput(name, description, rights)

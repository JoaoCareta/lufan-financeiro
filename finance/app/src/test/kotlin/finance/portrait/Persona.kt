package finance.portrait

import finance.Demo
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.util.UUID

/**
 * Perfis dos retratos, cada um uma conta do `seed/demo` (e do `infra/realm.json`). [UNKNOWN] é um token válido do emissor da
 * demonstração cuja conta não existe no banco: quem entrou no Keycloak e nunca foi cadastrado aqui.
 */
enum class Persona(val account: UUID?) {
    ANONYMOUS(null),
    UNKNOWN(UUID.fromString("00000000-0000-4000-8000-0000000000ff")),
    UNGRANTED(Demo.ungranted),
    READER(Demo.reader),
    RESTRICTED(Demo.restricted),
    ADMINISTRATOR(Demo.administrator),
    OTHER_ADMINISTRATOR(Demo.otherAdministrator),
}

/** O token de teste da conta; `null` para quem chega sem token. */
fun Persona.auth(): RequestPostProcessor? = account?.let(Demo::token)

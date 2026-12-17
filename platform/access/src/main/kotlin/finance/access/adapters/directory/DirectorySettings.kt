package finance.access.adapters.directory

import finance.shared.web.DirectoryStatus
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpRequest
import java.nio.file.Files
import java.nio.file.Path

/**
 * Configuração do diretório de identidades: o endereço dele e a pasta com o segredo do cliente de serviço de cada realm, em
 * `<realm>.secret` (modo 600). Um segredo vazado alcança um realm só.
 */
@Component
class DirectorySettings(
    @param:Value("\${FINANCE_DIRECTORY_BASE:}") private val address: String,
    @param:Value("\${FINANCE_DIRECTORY_SECRETS:}") private val secrets: String,
) : DirectoryStatus {
    // Quem confere o endereço é o próprio cliente HTTP. Sem isto, o errado só falharia no primeiro cadastro de pessoa.
    init {
        require(address.isBlank() || runCatching { HttpRequest.newBuilder(URI.create(address)) }.isSuccess) {
            "FINANCE_DIRECTORY_BASE precisa ser um endereço completo, com http:// ou https://"
        }
    }

    val base get() = address.trimEnd('/')

    /** Indica se o processo recebeu a configuração; não contata o diretório. */
    override val configured: Boolean get() = address.isNotBlank() && secrets.isNotBlank()

    /** Segredo do cliente de serviço no [realm], ou nulo sem configuração para ele. */
    fun secretFor(realm: String): String? {
        if (!configured) return null
        val file = Path.of(secrets, "$realm.secret")
        return if (Files.isRegularFile(file)) Files.readString(file).trim().ifEmpty { null } else null
    }
}

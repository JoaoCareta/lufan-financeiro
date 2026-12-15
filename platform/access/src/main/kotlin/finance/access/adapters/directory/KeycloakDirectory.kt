package finance.access.adapters.directory

import finance.access.application.DirectoryIdentity
import finance.access.application.TenantRepository
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.emailInUse
import finance.access.domain.identityRefused
import finance.access.domain.identityTaken
import finance.access.domain.loginInUse
import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

private val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(4)
private val TIMEOUT: Duration = Duration.ofSeconds(8)

/** Cliente de serviço no realm de cada cliente, com permissão só para administrar os usuários dele. */
private const val SERVICE_CLIENT = "financeiro-directory"

/** Atributo do usuário com o id da conta daqui: só ele deixa uma criação repetida retomar o login que já existe. */
private const val ACCOUNT_ATTRIBUTE = "financeiroAccountId"

/** Administra os logins no Keycloak, cada conta no realm do próprio emissor. */
@Component
class KeycloakDirectory(private val json: ObjectMapper, private val settings: DirectorySettings, private val tenants: TenantRepository) :
    DirectoryIdentity {
    private val http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()

    override fun provision(issuer: String, account: UUID, input: PersonInput): String {
        val realm = Realm(issuer)
        val user = credentials(input.temporaryPassword) + contact(input.trimmedEmail?.ifEmpty { null }) + mapOf(
            "username" to input.trimmedLogin,
            "firstName" to input.trimmedName,
            "enabled" to true,
            "attributes" to mapOf(ACCOUNT_ATTRIBUTE to listOf(account.toString())),
            "requiredActions" to listOf("UPDATE_PASSWORD"),
        )
        val result = send(realm.request("").POST(body(user)), setOf(HTTP_CREATED, HTTP_CONFLICT))
        if (result.statusCode() == HTTP_CONFLICT) return resumed(realm, input.trimmedLogin, account)
        return result.headers().firstValue("Location").orElse("").substringAfterLast("/").ifBlank { unavailable() }
    }

    /** O diretório já tem o login ou o e-mail: retoma a criação só quando o login traz o atributo desta conta. */
    private fun resumed(realm: Realm, login: String, account: UUID): String {
        val query = "?exact=true&briefRepresentation=false&username=" + segment(login)
        val found = json.readTree(send(realm.request(query).GET(), setOf(HTTP_OK)).body())
        // Nenhum usuário com o login: o conflito da criação veio do e-mail.
        if (found.isEmpty) throw emailInUse()
        val match = found.singleOrNull()?.takeIf { it.belongsTo(login, account) } ?: throw loginInUse()
        return match.path("id").asString("").ifBlank { unavailable() }
    }

    /** O diretório aplica as mudanças juntas. Uma senha temporária já faz o próximo acesso pedir outra. */
    override fun update(identity: Actor, change: IdentityChange) {
        val names = mapOf("username" to change.newLogin, "firstName" to change.newName).filterValues { it != null }
        put(identity, names + credentials(change.password) + contact(change.newEmail), setOf(HTTP_NO_CONTENT))
    }

    /** O id do diretório continua ligado à conta removida; o usuário e o e-mail ficam livres para um novo cadastro. */
    override fun disable(identity: Actor) = put(
        identity,
        mapOf("enabled" to false, "username" to "removido." + identity.subject, "email" to ""),
        setOf(HTTP_NO_CONTENT, HTTP_NOT_FOUND),
    )

    private fun put(identity: Actor, changes: Map<String, Any?>, accepted: Set<Int>) {
        send(Realm(identity.issuer).request("/" + segment(identity.subject)).PUT(body(changes)), accepted)
    }

    private fun credentials(password: String?): Map<String, Any> =
        password?.let { mapOf("credentials" to listOf(mapOf("type" to "password", "value" to it, "temporary" to true))) }.orEmpty()

    /** O administrador digitou o e-mail, então ele vale como confirmado: é para ele que vai a recuperação de senha. */
    private fun contact(email: String?): Map<String, Any> =
        email?.let { mapOf("email" to it, "emailVerified" to it.isNotEmpty()) }.orEmpty()

    private fun body(value: Any) = HttpRequest.BodyPublishers.ofString(json.writeValueAsString(value))

    private fun send(request: HttpRequest.Builder, accepted: Set<Int>): HttpResponse<String> {
        val response = exchange(request)
        if (response.statusCode() !in accepted) throw refusal(response.statusCode(), reasons(response.body()))
        return response
    }

    private fun exchange(request: HttpRequest.Builder): HttpResponse<String> = try {
        http.send(request.timeout(TIMEOUT).build(), HttpResponse.BodyHandlers.ofString())
    } catch (_: IOException) {
        unavailable()
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        unavailable()
    }

    /** As mensagens da recusa, em minúsculas: a principal e a de cada campo; vazio quando a resposta não é JSON. */
    private fun reasons(body: String): String = try {
        val reply = json.readTree(body)
        (listOf(reply) + reply.path("errors")).joinToString(" ") { it.path("errorMessage").asString("") }.lowercase()
    } catch (_: JacksonException) {
        ""
    }

    /** O realm do [issuer] com a sessão do cliente de serviço nele; sem cliente ativo ou sem segredo, nada chega ao diretório. */
    private inner class Realm(issuer: String) {
        private val name = tenants.realm(issuer) ?: unavailable()
        private val bearer = token(settings.secretFor(name) ?: unavailable())

        /** Pedido aos usuários do realm, com o [path] depois do endereço deles. */
        fun request(path: String): HttpRequest.Builder =
            HttpRequest.newBuilder(URI.create("${settings.base}/admin/realms/${segment(name)}/users$path"))
                .header("Authorization", "Bearer $bearer").header("Content-Type", "application/json")

        private fun token(secret: String): String {
            val form = "grant_type=client_credentials&client_id=$SERVICE_CLIENT&client_secret=" + segment(secret)
            val request = HttpRequest.newBuilder(URI.create("${settings.base}/realms/${segment(name)}/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form))
            val response = exchange(request)
            if (response.statusCode() != HTTP_OK) unavailable()
            return json.readTree(response.body()).path("access_token").asString("").ifBlank { unavailable() }
        }
    }
}

private fun segment(value: String) = URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")

private const val UNAVAILABLE = "Diretório de identidades indisponível"

private fun unavailable(): Nothing = throw DomainError.Unavailable(UNAVAILABLE)

/** O que o status fora dos aceitos quer dizer: 400, cadastro recusado; 409, login ou e-mail em uso; o resto, indisponível. */
private fun refusal(status: Int, reasons: String): DomainError = REFUSALS[status]?.invoke(reasons) ?: DomainError.Unavailable(UNAVAILABLE)

private val REFUSALS: Map<Int, (String) -> DomainError> = mapOf(
    HTTP_BAD_REQUEST to { _ -> identityRefused() },
    HTTP_CONFLICT to { reasons -> identityTaken(reasons) },
)

/** O login achado é o desta conta: o mesmo usuário e o atributo com o id dela. */
private fun JsonNode.belongsTo(login: String, account: UUID): Boolean = path("username").asString("").equals(login, ignoreCase = true) &&
    path("attributes").path(ACCOUNT_ATTRIBUTE).singleOrNull()?.asString("") == account.toString()

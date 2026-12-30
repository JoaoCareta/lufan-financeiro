package finance.access.adapters.directory

import finance.access.application.DirectoryIdentity
import finance.access.application.TenantRepository
import finance.access.domain.DirectoryPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.emailInUse
import finance.access.domain.identityRefused
import finance.access.domain.identityTaken
import finance.access.domain.loginInUse
import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import org.slf4j.LoggerFactory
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
class KeycloakDirectory(
    private val json: ObjectMapper,
    private val settings: DirectorySettings,
    private val tenants: TenantRepository,
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(),
) : DirectoryIdentity {
    override fun provision(issuer: String, account: UUID, input: PersonInput): String {
        val realm = Realm(issuer)
        val email = input.trimmedEmail
        val user = named(input.trimmedLogin, input.trimmedName) + credentials(input.temporaryPassword) + mapOf(
            "enabled" to true,
            "attributes" to mapOf(ACCOUNT_ATTRIBUTE to listOf(account.toString())),
            "requiredActions" to listOf("UPDATE_PASSWORD"),
        )
        val created = user + if (email.isEmpty()) emptyMap() else contact(email)
        val result = realm.send("", setOf(HTTP_CREATED, HTTP_CONFLICT)) { POST(body(created)) }
        if (result.statusCode() == HTTP_CONFLICT) return resumed(realm, input.trimmedLogin, account, user + contact(email))
        return result.headers().firstValue("Location").orElse("").substringAfterLast("/").ifBlank { realm.unavailable("no id") }
    }

    /** A busca exata só compara o usuário; o login desativado também vem nela, e aqui não vale. */
    override fun find(issuer: String, login: String): DirectoryPerson? {
        val realm = Realm(issuer)
        val match = realm.named(login, brief = true).singleOrNull()?.takeIf { it.isActive(login) } ?: return null
        val name = listOf("firstName", "lastName").map(match::text).filter(String::isNotBlank).joinToString(" ")
        return DirectoryPerson(realm.id(match), match.text("username"), name, match.text("email"))
    }

    /**
     * O diretório já tem o login ou o e-mail: retoma a criação só quando o login traz o atributo desta conta. O [user] enviado
     * agora é gravado por cima: a tentativa que criou o login pode ter levado outro e-mail, e a recuperação de senha iria para ele.
     */
    private fun resumed(realm: Realm, login: String, account: UUID, user: Map<String, Any>): String {
        val found = realm.named(login, brief = false)
        // Nenhum usuário com o login: o conflito da criação veio do e-mail.
        if (found.isEmpty) throw emailInUse()
        val match = found.singleOrNull()?.takeIf { it.belongsTo(login, account) } ?: throw loginInUse()
        val id = realm.id(match)
        realm.put(id, user, setOf(HTTP_NO_CONTENT))
        return id
    }

    /**
     * O login, o nome e o e-mail vão sempre juntos, mesmo os que não mudaram: se uma edição anterior chegou aqui e se perdeu no
     * banco, esta a corrige. Uma senha temporária já faz o próximo acesso pedir outra.
     */
    override fun update(identity: Actor, change: IdentityChange) {
        val user = named(change.login, change.name) + contact(change.email) + credentials(change.password)
        Realm(identity.issuer).put(identity.subject, user, setOf(HTTP_NO_CONTENT))
    }

    /** O id do diretório continua ligado à conta removida; o usuário e o e-mail ficam livres para um novo cadastro. */
    override fun disable(identity: Actor) = Realm(identity.issuer).put(
        identity.subject,
        mapOf("enabled" to false, "username" to "removido." + identity.subject, "email" to ""),
        setOf(HTTP_NO_CONTENT, HTTP_NOT_FOUND),
    )

    private fun named(login: String, name: String) = mapOf("username" to login, "firstName" to name)

    private fun credentials(password: String?): Map<String, Any> =
        password?.let { mapOf("credentials" to listOf(mapOf("type" to "password", "value" to it, "temporary" to true))) }.orEmpty()

    /** O administrador digitou o e-mail, então ele vale como confirmado: é para ele que vai a recuperação de senha. */
    private fun contact(email: String) = mapOf("email" to email, "emailVerified" to email.isNotEmpty())

    private fun body(value: Any) = HttpRequest.BodyPublishers.ofString(json.writeValueAsString(value))

    /** As mensagens da recusa, em minúsculas: a principal e a de cada campo; vazio quando a resposta não é JSON. */
    private fun reasons(body: String): String = try {
        val reply = json.readTree(body)
        (listOf(reply) + reply.path("errors")).joinToString(" ") { it.path("errorMessage").asString("") }.lowercase()
    } catch (_: JacksonException) {
        ""
    }

    /** O realm do [issuer] com a sessão do cliente de serviço nele; sem cliente ativo ou sem segredo, nada chega ao diretório. */
    private inner class Realm(issuer: String) {
        private val name = tenants.realm(issuer) ?: unavailable(issuer, "no active client")
        private val bearer = token(settings.secretFor(name) ?: unavailable("no secret"))

        /** Um pedido aos usuários do realm, com o [path] depois do endereço deles. */
        fun send(path: String, accepted: Set<Int>, method: HttpRequest.Builder.() -> HttpRequest.Builder): HttpResponse<String> {
            val address = URI.create("${settings.base}/admin/realms/${segment(name)}/users$path")
            val request = HttpRequest.newBuilder(
                address,
            ).header("Authorization", "Bearer $bearer").header("Content-Type", "application/json")
            val response = exchange(request.method())
            if (response.statusCode() !in accepted) throw refusal(response)
            return response
        }

        /** Quem tem exatamente este [login], ativo ou não; a resposta [brief] vem sem os atributos. */
        fun named(login: String, brief: Boolean): JsonNode {
            val query = "?exact=true&briefRepresentation=$brief&username=" + segment(login)
            return json.readTree(send(query, setOf(HTTP_OK)) { GET() }.body())
        }

        fun id(user: JsonNode): String = user.text("id").ifBlank { unavailable("no id") }

        fun put(id: String, user: Map<String, Any>, accepted: Set<Int>) {
            send("/" + segment(id), accepted) { PUT(body(user)) }
        }

        fun unavailable(reason: String): Nothing = unavailable(name, reason)

        /** O que o status fora dos aceitos quer dizer: 400, cadastro recusado; 409, login ou e-mail em uso; o resto, indisponível. */
        private fun refusal(response: HttpResponse<String>): DomainError {
            log.warn(FAILURE, name, "status=${response.statusCode()}")
            return REFUSALS[response.statusCode()]?.invoke(reasons(response.body())) ?: DomainError.Unavailable(UNAVAILABLE)
        }

        private fun token(secret: String): String {
            val form = "grant_type=client_credentials&client_id=$SERVICE_CLIENT&client_secret=" + segment(secret)
            val request = HttpRequest.newBuilder(URI.create("${settings.base}/realms/${segment(name)}/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form))
            val response = exchange(request)
            if (response.statusCode() != HTTP_OK) unavailable("token status=${response.statusCode()}")
            return json.readTree(response.body()).path("access_token").asString("").ifBlank { unavailable("no token") }
        }

        private fun exchange(request: HttpRequest.Builder): HttpResponse<String> = try {
            http.send(request.timeout(TIMEOUT).build(), HttpResponse.BodyHandlers.ofString())
        } catch (failure: IOException) {
            unavailable(failure.javaClass.simpleName)
        } catch (failure: InterruptedException) {
            Thread.currentThread().interrupt()
            unavailable(failure.javaClass.simpleName)
        }
    }
}

private fun segment(value: String) = URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")

private const val UNAVAILABLE = "Diretório de identidades indisponível"

private val log = LoggerFactory.getLogger("finance.directory")

/** Só o realm e o motivo: o segredo, o pedido e a resposta do diretório ficam fora do log. */
private const val FAILURE = "directory realm={} {}"

private fun unavailable(realm: String, reason: String): Nothing {
    log.warn(FAILURE, realm, reason)
    throw DomainError.Unavailable(UNAVAILABLE)
}

private val REFUSALS: Map<Int, (String) -> DomainError> = mapOf(
    HTTP_BAD_REQUEST to { _ -> identityRefused() },
    HTTP_CONFLICT to { reasons -> identityTaken(reasons) },
)

private fun JsonNode.text(field: String) = path(field).asString("")

private fun JsonNode.isNamed(login: String) = text("username").equals(login, ignoreCase = true)

private fun JsonNode.isActive(login: String) = isNamed(login) && path("enabled").asBoolean(false)

/** O login achado é o desta conta: o mesmo usuário e o atributo com o id dela. */
private fun JsonNode.belongsTo(login: String, account: UUID): Boolean = isNamed(login) &&
    path("attributes").path(ACCOUNT_ATTRIBUTE).singleOrNull()?.asString("") == account.toString()

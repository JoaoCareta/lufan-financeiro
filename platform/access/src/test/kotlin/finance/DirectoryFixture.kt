package finance

import com.sun.net.httpserver.HttpServer
import finance.access.adapters.directory.DirectorySettings
import finance.access.adapters.directory.KeycloakDirectory
import finance.access.application.TenantRepository
import finance.access.domain.AdminPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.TenantAddress
import tools.jackson.databind.json.JsonMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.UUID

/** Um diretório de identidades falso: guarda os pedidos e responde o que o teste mandar. O realm `grupo` tem segredo. */
class DirectoryFixture : AutoCloseable {
    class Call(val line: String, val bearer: String?, val body: String)

    val issuer = "https://login.example/realms/grupo"
    val account: UUID = UUID(0, 1)
    val calls = mutableListOf<Call>()
    var token = 200 to """{"access_token":"sessao"}"""

    /** Responde a um pedido aos usuários, pelo método: status, corpo e o `Location` da criação. */
    var users: (String) -> Triple<Int, String, String?> = { Triple(204, "", null) }

    private val secrets = Files.createTempDirectory("segredos").also { Files.writeString(it.resolve("grupo.secret"), "segredo-do-grupo\n") }
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.bufferedReader().readText()
            calls += Call("${exchange.requestMethod} ${exchange.requestURI}", exchange.requestHeaders.getFirst("Authorization"), body)
            val session = exchange.requestURI.path.endsWith("/token")
            val (status, reply, location) = if (session) Triple(token.first, token.second, null) else users(exchange.requestMethod)
            location?.let { exchange.responseHeaders.add("Location", it) }
            val bytes = reply.toByteArray()
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1L else bytes.size.toLong())
            exchange.responseBody.use { if (bytes.isNotEmpty()) it.write(bytes) }
        }
        start()
    }

    /** O realm sai do fim do emissor; o emissor de outro endereço não é de cliente nenhum. */
    private val tenants = object : TenantRepository {
        override fun realm(issuer: String) = issuer.takeIf { it.startsWith("https://login.example/") }?.substringAfterLast("/")

        override fun addresses() = emptyList<TenantAddress>()

        override fun count() = 1
    }

    val base = "http://${server.address.hostString}:${server.address.port}/auth"
    val directory = directory()

    fun settings(base: String = this.base, secrets: String = this.secrets.toString()) = DirectorySettings(base, secrets)

    fun directory(settings: DirectorySettings = settings()) = KeycloakDirectory(JsonMapper.builder().build(), settings, tenants)

    fun input(login: String = "maria", name: String = "Maria", password: String? = "Temporaria-4567", email: String = "") =
        PersonInput(name, login, temporaryPassword = password, email = email)

    /** A edição de Maria pela administração, inteira, com só o que muda. */
    fun change(
        login: String = "maria",
        name: String = "Maria",
        password: String? = null,
        email: String = "antigo@x.example",
    ): IdentityChange {
        val prior = AdminPerson(account, "Maria", "maria", false, 1, emptyList(), emptyList(), email = "antigo@x.example")
        return IdentityChange(prior, input(login, name, password, email))
    }

    /** O diretório sai do ar, com a configuração e o segredo no lugar. */
    fun stop() = server.stop(0)

    override fun close() {
        stop()
        secrets.toFile().deleteRecursively()
    }
}

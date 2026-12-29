package finance

import finance.access.adapters.directory.DirectorySettings
import finance.access.adapters.directory.KeycloakDirectory
import finance.access.application.TenantRepository
import finance.access.domain.AdminPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PeopleSource
import finance.access.domain.TenantAddress
import finance.shared.kernel.GroupId
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import tools.jackson.databind.json.JsonMapper
import java.net.ConnectException
import java.net.http.HttpClient
import java.net.http.HttpHeaders
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.nio.file.Files
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Flow

private const val ORIGIN = "http://directory.example"

/**
 * Um diretório de identidades falso: guarda os pedidos e responde o que o teste mandar. O realm `grupo` tem segredo.
 *
 * Ele fica no lugar do cliente HTTP, sem rede: até a conexão da máquina com ela mesma fica parada por segundos de vez em quando, e
 * o pedido passaria do limite. Quem prova o pedido pela rede, ao Keycloak, é a jornada `user-administration.spec.ts`.
 */
class DirectoryFixture : AutoCloseable {
    class Call(val line: String, val bearer: String?, val body: String, val limit: Duration?)

    val issuer = "https://login.example/realms/grupo"
    val account: UUID = UUID(0, 1)
    val calls = mutableListOf<Call>()
    var token = 200 to """{"access_token":"sessao"}"""

    /** Responde a um pedido aos usuários, pelo método: status, corpo e o `Location` da criação. */
    var users: (String) -> Triple<Int, String, String?> = { Triple(204, "", null) }

    private val secrets = Files.createTempDirectory("segredos").also { Files.writeString(it.resolve("grupo.secret"), "segredo-do-grupo\n") }
    private var online = true
    private val http = mock(HttpClient::class.java) { send -> answer(send.getArgument(0)) }

    /** Como o `HttpClient.send`: o chamador interrompido e o diretório fora do ar não chegam a ter resposta. */
    private fun answer(request: HttpRequest): HttpResponse<*> {
        if (Thread.interrupted()) throw InterruptedException()
        if (!online) throw ConnectException()
        val line = "${request.method()} ${request.uri().toString().removePrefix(ORIGIN)}"
        calls += Call(line, request.headers().firstValue("Authorization").orElse(null), text(request), request.timeout().orElse(null))
        val (status, reply, location) = if (line.endsWith("/token")) Triple(token.first, token.second, null) else users(request.method())
        val headers = HttpHeaders.of(location?.let { mapOf("Location" to listOf(it)) }.orEmpty()) { _, _ -> true }
        return mock(HttpResponse::class.java).also {
            doReturn(status).`when`(it).statusCode()
            doReturn(reply).`when`(it).body()
            doReturn(headers).`when`(it).headers()
        }
    }

    private fun text(request: HttpRequest): String {
        val text = StringBuilder()
        val reader = object : Flow.Subscriber<ByteBuffer> {
            override fun onSubscribe(subscription: Flow.Subscription) = subscription.request(Long.MAX_VALUE)

            override fun onNext(part: ByteBuffer) {
                text.append(Charsets.UTF_8.decode(part))
            }

            override fun onError(failure: Throwable) = throw failure

            override fun onComplete() = Unit
        }
        request.bodyPublisher().ifPresent { it.subscribe(reader) }
        return text.toString()
    }

    /** O realm sai do fim do emissor; o emissor de outro endereço não é de cliente nenhum. */
    private val tenants = object : TenantRepository {
        override fun realm(issuer: String) = issuer.takeIf { it.startsWith("https://login.example/") }?.substringAfterLast("/")

        override fun addresses() = emptyList<TenantAddress>()

        override fun count() = 1

        override fun peopleSource(group: GroupId) = PeopleSource.OWN
    }

    val base = "$ORIGIN/auth"
    val directory = directory()

    fun settings(base: String = this.base, secrets: String = this.secrets.toString()) = DirectorySettings(base, secrets)

    fun directory(settings: DirectorySettings = settings()) = KeycloakDirectory(JsonMapper.builder().build(), settings, tenants, http)

    fun input(login: String = "maria", name: String = "Maria", password: String? = "Temporaria-4567", email: String = "") =
        personInput(name, login, temporaryPassword = password, email = email)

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
    fun stop() {
        online = false
    }

    override fun close() {
        secrets.toFile().deleteRecursively()
    }
}

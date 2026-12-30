package finance

import finance.access.domain.DirectoryPerson
import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

/** O que a API pede ao diretório de identidades e como ela entende as recusas dele. */
@Tag("unit")
class DirectoryIdentityTest {
    private val fixture = DirectoryFixture()
    private val directory = fixture.directory
    private val issuer = fixture.issuer
    private val maria = Actor(issuer, "id-de-maria")
    private val json = JsonMapper.builder().build()
    private val users = "/auth/admin/realms/grupo/users"

    @AfterEach fun close() = fixture.close()

    private val noEmail = mapOf("email" to "", "emailVerified" to false)

    private fun verified(email: String) = mapOf("email" to email, "emailVerified" to true)

    private fun tree(value: Any): JsonNode = json.valueToTree(value)

    private fun provision(email: String = "") = directory.provision(issuer, fixture.account, fixture.input(email = email))

    private inline fun <reified E : DomainError> refusal(noinline request: () -> Unit) = assertThrows<E>(request).message

    private fun unavailable(request: () -> Unit) =
        assertEquals("Diretório de identidades indisponível", refusal<DomainError.Unavailable>(request))

    private fun found(vararg accounts: String) {
        val rows = accounts.map { """{"id":"id-de-maria","username":"MARIA","attributes":{"financeiroAccountId":["$it"]}}""" }
        reply("GET" to Triple(200, rows.toString(), null), "POST" to Triple(409, "", null))
    }

    /** O que o diretório responde a cada método; o que não está aqui dá certo, sem corpo. */
    private fun reply(vararg replies: Pair<String, Triple<Int, String, String?>>) {
        fixture.users = { method -> replies.toMap()[method] ?: Triple(204, "", null) }
    }

    /** O cadastro de Maria como vai numa criação, sem o e-mail. */
    private val user = mapOf(
        "username" to "maria",
        "firstName" to "Maria",
        "enabled" to true,
        "attributes" to mapOf("financeiroAccountId" to listOf(fixture.account.toString())),
        "requiredActions" to listOf("UPDATE_PASSWORD"),
        "credentials" to listOf(mapOf("type" to "password", "value" to "Temporaria-4567", "temporary" to true)),
    )

    /** O segredo e a sessão são do realm da conta, e a senha temporária obriga a troca no primeiro acesso. */
    @Test fun aNewLoginIsCreatedInTheRealmOfTheClientAndAsksForAnotherPassword() {
        fixture.users = { Triple(201, "", "http://d/auth/admin/realms/grupo/users/id-de-maria") }
        assertEquals("id-de-maria", provision("maria@x.example"))
        assertEquals(listOf("POST /auth/realms/grupo/protocol/openid-connect/token", "POST $users"), fixture.calls.map { it.line })
        val (session, creation) = fixture.calls
        // Sem o limite, um diretório parado prenderia o pedido, com a transação aberta.
        assertEquals(List(2) { Duration.ofSeconds(8) }, fixture.calls.map { it.limit })
        assertEquals("grant_type=client_credentials&client_id=financeiro-directory&client_secret=segredo-do-grupo", session.body)
        assertEquals("Bearer sessao", creation.bearer)
        assertEquals(tree(user + verified("maria@x.example")), json.readTree(creation.body))
        provision()
        assertEquals(tree(user), json.readTree(fixture.calls.last().body))
    }

    /** A criação repetida só retoma o login que traz o id desta conta; nunca toma o de outra pessoa. */
    @Test fun aRepeatedCreationResumesOnlyTheLoginOfTheSameAccount() {
        found(fixture.account.toString())
        assertEquals("id-de-maria", provision())
        val search = "GET $users?exact=true&briefRepresentation=false&username=maria"
        assertEquals(listOf(search, "PUT $users/id-de-maria"), fixture.calls.takeLast(2).map { it.line })
        for (others in listOf(arrayOf("outra-conta"), arrayOf(fixture.account.toString(), "outra-conta"))) {
            found(*others)
            assertEquals("Login em uso", refusal<DomainError.Conflict> { provision() })
        }
        found()
        assertEquals("E-mail em uso", refusal<DomainError.Conflict> { provision("maria@x.example") })
        for (row in listOf("""{"username":"outra"}""", """{"username":"maria"}""")) {
            reply("GET" to Triple(200, "[$row]", null), "POST" to Triple(409, "", null))
            assertEquals("Login em uso", refusal<DomainError.Conflict> { provision() })
        }
        assertEquals(1, fixture.calls.count { it.line.startsWith("PUT") })
    }

    /**
     * A tentativa anterior pode ter criado o login com um e-mail errado e se perdido no caminho. Se a retomada não gravasse o
     * que foi enviado agora, a recuperação de senha continuaria indo para o endereço de outra pessoa.
     */
    @Test fun aResumedCreationWritesWhatWasSentNow() {
        found(fixture.account.toString())
        provision("maria@x.example")
        assertEquals(tree(user + verified("maria@x.example")), json.readTree(fixture.calls.last().body))
        provision()
        assertEquals(tree(user + noEmail), json.readTree(fixture.calls.last().body))
        val taken = Triple(409, """{"errorMessage":"User exists with same email"}""", null)
        val found = """[{"id":"id-de-maria","username":"maria","attributes":{"financeiroAccountId":["${fixture.account}"]}}]"""
        reply("GET" to Triple(200, found, null), "POST" to Triple(409, "", null), "PUT" to taken)
        assertEquals("E-mail em uso", refusal<DomainError.Conflict> { provision("maria@x.example") })
    }

    private fun person(login: String, enabled: Boolean = true, id: String = "id-de-maria") =
        """{"id":"$id","username":"$login","firstName":"Maria","lastName":"Silva","email":"maria@x.example","enabled":$enabled}"""

    /** A pessoa que o ERP mantém é só lida, pelo login inteiro. */
    @Test fun aLoginIsFoundByItsExactNameWithoutWriting() {
        reply("GET" to Triple(200, "[${person("maria.s")}]", null))
        assertEquals(DirectoryPerson("id-de-maria", "maria.s", "Maria Silva", "maria@x.example"), directory.find(issuer, "maria.s"))
        val search = "GET $users?exact=true&briefRepresentation=true&username=maria.s"
        assertEquals(listOf("POST /auth/realms/grupo/protocol/openid-connect/token", search), fixture.calls.map { it.line })
        reply("GET" to Triple(200, """[{"id":"x","username":"maria.s","enabled":true}]""", null))
        assertEquals(DirectoryPerson("x", "maria.s", "", ""), directory.find(issuer, "maria.s"))
    }

    /** O login desativado no ERP não entra aqui, e a resposta com outro login não é a da pessoa procurada. */
    @Test fun onlyAnActiveLoginWithThatNameIsFound() {
        val active = person("maria")
        val replies = listOf("[]", "[${person("maria", enabled = false)}]", "[${person("maria.s")}]", "[$active,$active]")
        for (found in replies + """[{"id":"x","username":"maria"}]""") {
            reply("GET" to Triple(200, found, null))
            assertNull(directory.find(issuer, "maria"), found)
        }
        reply("GET" to Triple(200, "[${person("maria", id = "")}]", null))
        unavailable { directory.find(issuer, "maria") }
        reply("GET" to Triple(403, "", null))
        unavailable { directory.find(issuer, "maria") }
    }

    /** O login, o nome e o e-mail vão juntos: uma edição que se perdeu no caminho é corrigida pela seguinte. */
    @Test fun anEditSendsTheWholeIdentity() {
        val credentials = mapOf("credentials" to listOf(mapOf("type" to "password", "value" to "Temporaria-7890", "temporary" to true)))
        val before = mapOf("username" to "maria", "firstName" to "Maria") + verified("antigo@x.example")
        val edits = listOf(
            fixture.change(login = "maria.p", name = "Maria P.") to before + mapOf("username" to "maria.p", "firstName" to "Maria P."),
            fixture.change(name = "Maria P.") to before + mapOf("firstName" to "Maria P."),
            fixture.change(password = "Temporaria-7890") to before + credentials,
            fixture.change(email = "maria@x.example") to before + verified("maria@x.example"),
            fixture.change(email = "") to before + noEmail,
        )
        for ((change, sent) in edits) {
            directory.update(maria, change)
            assertEquals("PUT $users/id-de-maria", fixture.calls.last().line)
            assertEquals(tree(sent), json.readTree(fixture.calls.last().body))
        }
    }

    /** Remover libera o login e o e-mail para um novo cadastro; o usuário que o diretório já não tem não impede. */
    @Test fun aDisabledLoginFreesItsNameAndEmail() {
        val released = tree(mapOf("enabled" to false, "username" to "removido.id-de-maria", "email" to ""))
        for (status in listOf(204, 404)) {
            fixture.users = { Triple(status, "", null) }
            directory.disable(maria)
            assertEquals(released, json.readTree(fixture.calls.last().body))
        }
    }

    /** O 409 de uma edição diz qual dos dois está em uso quando a mensagem do diretório cita um só. */
    @Test fun aConflictSaysWhetherTheLoginOrTheEmailIsTaken() {
        val replies = mapOf(
            """{"errorMessage":"User exists with same email"}""" to "E-mail em uso",
            """{"field":"email","errorMessage":"emailExistsMessage","params":["email","username@x.example"]}""" to "E-mail em uso",
            """{"errorMessage":"User exists with same username"}""" to "Login em uso",
            """{"errors":[{"field":"username","errorMessage":"usernameExistsMessage"}]}""" to "Login em uso",
            """{"errorMessage":"User exists with same username or email"}""" to "Login ou e-mail em uso",
            "<html>conflito</html>" to "Login ou e-mail em uso",
            "" to "Login ou e-mail em uso",
        )
        for ((reply, message) in replies) {
            fixture.users = { Triple(409, reply, null) }
            assertEquals(message, refusal<DomainError.Conflict> { directory.update(maria, fixture.change(login = "paulo")) }, reply)
        }
    }

    @Test fun otherFailuresKeepTheirMeaning() {
        fixture.users = { Triple(400, "", null) }
        assertEquals("Cadastro recusado pelo diretório", refusal<DomainError.Invalid> { provision() })
        fixture.users = { Triple(403, "", null) }
        unavailable { directory.update(maria, fixture.change(login = "paulo")) }
        // Criado sem dizer o id, ou achado sem ele: sem o id, a conta não teria a quem se ligar.
        fixture.users = { Triple(201, "", null) }
        unavailable { provision() }
        val nameless = """[{"username":"maria","attributes":{"financeiroAccountId":["${fixture.account}"]}}]"""
        reply("GET" to Triple(200, nameless, null), "POST" to Triple(409, "", null))
        unavailable { provision() }
        for (refused in listOf(401 to "", 200 to "{}")) {
            fixture.token = refused
            unavailable { provision() }
        }
    }

    /** Quem opera a instalação descobre o motivo no log, com o realm e o status, sem o segredo nem o que o diretório devolveu. */
    @Test fun aFailureIsLoggedWithoutTheSecretNorTheReply() {
        val logged = logged("finance.directory") {
            fixture.users = { Triple(403, "corpo-do-diretorio", null) }
            unavailable { directory.update(maria, fixture.change(login = "paulo")) }
            fixture.token = 401 to "corpo-do-diretorio"
            unavailable { provision() }
            unavailable { directory.disable(Actor("https://login.example/realms/sem-segredo", "x")) }
            fixture.token = 200 to ""
            fixture.stop()
            unavailable { directory.disable(maria) }
        }
        val reasons = listOf("status=403", "token status=401", "no secret", "ConnectException")
        assertEquals(
            reasons.zip(listOf("grupo", "grupo", "sem-segredo", "grupo")) { reason, realm ->
                "WARN directory realm=$realm $reason"
            },
            logged,
        )
    }

    /** Emissor sem cliente ativo, realm sem segredo ou processo sem configuração: nada chega ao diretório. */
    @Test fun withoutARealmOrASecretNothingIsSent() {
        unavailable { directory.disable(Actor("https://outro.example/realms/grupo", "x")) }
        unavailable { directory.disable(Actor("https://login.example/realms/sem-segredo", "x")) }
        unavailable { fixture.directory(fixture.settings(base = "")).disable(maria) }
        unavailable { fixture.directory(fixture.settings(secrets = " ")).disable(maria) }
        assertTrue(fixture.calls.isEmpty())
    }

    @Test fun theConfigurationNeedsTheAddressAndTheSecrets() {
        assertTrue(fixture.settings().configured)
        assertFalse(fixture.settings(base = " ").configured)
        assertFalse(fixture.settings(secrets = "").configured)
        assertEquals("http://d/auth", fixture.settings(base = "http://d/auth/").base)
    }

    /** Aceito aqui, o endereço errado só apareceria no primeiro cadastro, como "Dados inválidos", com a API se dizendo pronta. */
    @Test fun anAddressThatIsNotHttpStopsTheStart() {
        fixture.settings(base = "https://login.example/auth")
        for (wrong in listOf("identity:8080/auth", "identity/auth", "ftp://identity/auth", "http:///auth", "http://d/a b")) {
            val refusal = assertThrows<IllegalArgumentException>(wrong) { fixture.settings(base = wrong) }
            assertEquals("FINANCE_DIRECTORY_BASE precisa ser um endereço completo, com http:// ou https://", refusal.message, wrong)
        }
    }

    @Test fun anUnreachableOrInterruptedDirectoryIsUnavailable() {
        Thread.currentThread().interrupt()
        try {
            unavailable { directory.disable(maria) }
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
        fixture.stop()
        unavailable { directory.disable(maria) }
    }
}

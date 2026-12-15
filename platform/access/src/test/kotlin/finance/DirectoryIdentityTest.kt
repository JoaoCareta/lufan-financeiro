package finance

import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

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

    private fun tree(value: Any): JsonNode = json.valueToTree(value)

    private fun provision(email: String? = null) = directory.provision(issuer, fixture.account, fixture.input(email = email))

    private inline fun <reified E : DomainError> refusal(noinline request: () -> Unit) = assertThrows<E>(request).message

    private fun unavailable(request: () -> Unit) =
        assertEquals("Diretório de identidades indisponível", refusal<DomainError.Unavailable>(request))

    private fun found(vararg accounts: String) {
        val rows = accounts.map { """{"id":"id-de-maria","username":"MARIA","attributes":{"financeiroAccountId":["$it"]}}""" }
        fixture.users = { method -> if (method == "GET") Triple(200, rows.toString(), null) else Triple(409, "", null) }
    }

    /** O segredo e a sessão são do realm da conta, e a senha temporária obriga a troca no primeiro acesso. */
    @Test fun aNewLoginIsCreatedInTheRealmOfTheClientAndAsksForAnotherPassword() {
        fixture.users = { Triple(201, "", "http://d/auth/admin/realms/grupo/users/id-de-maria") }
        assertEquals("id-de-maria", provision("maria@x.example"))
        assertEquals(listOf("POST /auth/realms/grupo/protocol/openid-connect/token", "POST $users"), fixture.calls.map { it.line })
        val (session, creation) = fixture.calls
        assertEquals("grant_type=client_credentials&client_id=financeiro-directory&client_secret=segredo-do-grupo", session.body)
        assertEquals("Bearer sessao", creation.bearer)
        val user = mapOf(
            "username" to "maria",
            "firstName" to "Maria",
            "email" to "maria@x.example",
            "emailVerified" to true,
            "enabled" to true,
            "attributes" to mapOf("financeiroAccountId" to listOf(fixture.account.toString())),
            "requiredActions" to listOf("UPDATE_PASSWORD"),
            "credentials" to listOf(mapOf("type" to "password", "value" to "Temporaria-4567", "temporary" to true)),
        )
        assertEquals(tree(user), json.readTree(creation.body))
    }

    /** A criação repetida só retoma o login que traz o id desta conta; nunca toma o de outra pessoa. */
    @Test fun aRepeatedCreationResumesOnlyTheLoginOfTheSameAccount() {
        found(fixture.account.toString())
        assertEquals("id-de-maria", provision())
        assertEquals("GET $users?exact=true&briefRepresentation=false&username=maria", fixture.calls.last().line)
        for (others in listOf(arrayOf("outra-conta"), arrayOf(fixture.account.toString(), "outra-conta"))) {
            found(*others)
            assertEquals("Login em uso", refusal<DomainError.Conflict> { provision() })
        }
        found()
        assertEquals("E-mail em uso", refusal<DomainError.Conflict> { provision("maria@x.example") })
        for (row in listOf("""{"username":"outra"}""", """{"username":"maria"}""")) {
            fixture.users = { method -> if (method == "GET") Triple(200, "[$row]", null) else Triple(409, "", null) }
            assertEquals("Login em uso", refusal<DomainError.Conflict> { provision() })
        }
    }

    @Test fun anEditSendsOnlyWhatChanged() {
        val credential = listOf(mapOf("type" to "password", "value" to "Temporaria-7890", "temporary" to true))
        val edits = listOf(
            fixture.change(login = "maria.p", name = "Maria P.") to mapOf("username" to "maria.p", "firstName" to "Maria P."),
            fixture.change(name = "Maria P.") to mapOf("firstName" to "Maria P."),
            fixture.change(password = "Temporaria-7890") to mapOf("credentials" to credential),
            fixture.change(email = "maria@x.example") to mapOf("email" to "maria@x.example", "emailVerified" to true),
            fixture.change(email = "") to mapOf("email" to "", "emailVerified" to false),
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
        fixture.users = { method -> if (method == "GET") Triple(200, nameless, null) else Triple(409, "", null) }
        unavailable { provision() }
        for (refused in listOf(401 to "", 200 to "{}")) {
            fixture.token = refused
            unavailable { provision() }
        }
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

    @Test fun anUnreachableOrInterruptedDirectoryIsUnavailable() {
        Thread.currentThread().interrupt()
        try {
            unavailable { directory.disable(maria) }
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
        fixture.close()
        unavailable { fixture.directory(fixture.settings(secrets = System.getProperty("java.io.tmpdir"))).disable(maria) }
    }
}

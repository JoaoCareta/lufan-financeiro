package finance

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.shared.kernel.Actor
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.dao.QueryTimeoutException
import org.springframework.transaction.CannotCreateTransactionException
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.sql.SQLTransientConnectionException
import java.time.Duration
import java.util.UUID

/**
 * Nenhum pedido negado segura uma conexão enquanto pede outra: se segurasse, tantas negativas simultâneas quantas as
 * conexões do pool esperariam umas pelas outras, e a API pararia para todos os clientes.
 */
@Tag("unit")
class DenialConnectionsTest {
    private val access = AccessFixture()
    private val mvc = AccessMvc(access, Parties::class.java)
    private val ana = UUID(0, 2)
    private val reader = access.person(UUID(0, 3), "leitor", listOf(access.matriz))
    private val manager = access.person(UUID(0, 4), "gerente", listOf(access.matriz), administrator = true)
    private val people = "/api/companies/matriz/administration/people"

    @RestController
    @CompanyRoutes(CompanyModule.PARTIES)
    class Parties {
        @ScopedProjection
        @RequiresAction(Permission.PARTIES_OPEN)
        @GetMapping("/api/companies/{company}/parties")
        fun open(access: CompanyAccess) = access.company.value
    }

    @AfterEach fun signOut() = mvc.signOut()

    private fun assertDenied(actor: Actor, denial: String, method: String, path: String, body: String? = null) {
        mvc.signIn(actor)
        mvc.transactions.most = 0
        access.trail.clear()
        // Fora da janela da anterior, cada negativa abre a própria linha.
        access.now += Duration.ofMinutes(2)
        assertEquals(403 to "", mvc.call(method, path, body), path)
        assertEquals("$denial denied Sem acesso efetivo", access.trail.last(), path)
        assertEquals(1, mvc.transactions.most, "conexões seguradas ao mesmo tempo em $method $path")
    }

    @Test fun aDenialBeforeTheCommandHoldsOneConnection() {
        assertDenied(reader, "admin.open matriz", "GET", people)
        assertDenied(reader, "parties.open matriz", "GET", "/api/companies/matriz/parties")
        assertDenied(reader, "context.read filial", "GET", "/api/companies/filial/parties")
    }

    @Test fun aDenialInsideATransactionHoldsOneConnection() {
        assertDenied(Actor(access.issuer, "ninguem"), "context.read login", "GET", "/api/me/context")
        // O gerente passa pela rota, que é da matriz, e é negado na filial com o comando já aberto.
        access.person(ana, "ana", listOf(access.matriz, access.filial))
        val edit = """{"name":"Bia","login":"ana","email":"","temporaryPassword":null,"administrator":false,"profileId":null,""" +
            """"rules":[],"revision":1}"""
        assertDenied(manager, "admin.open filial", "PUT", "$people/$ana", edit)
        assertDenied(manager, "admin.open filial", "DELETE", "$people/$ana?revision=1")
    }

    /** A negativa que o histórico não conseguiu guardar continua negativa; quem opera a instalação a vê no log, sem dado do pedido. */
    @Test fun aDenialThatCannotBeRecordedIsStillADenial() {
        val exhausted = CannotCreateTransactionException("pool de leitor", SQLTransientConnectionException("pool de leitor"))
        val failures = listOf(exhausted to "SQLTransientConnectionException", QueryTimeoutException("leitor") to "QueryTimeoutException")
        mvc.signIn(reader)
        for ((failure, cause) in failures) {
            // A primeira transação é a da rota, que nega; a segunda é a do histórico.
            mvc.transactions.openings += listOf(null, failure)
            val lines = logged("finance.audit") { assertEquals(403 to "", mvc.call("GET", people)) }
            assertEquals(listOf("ERROR audit action=admin.open result=denied unrecorded=$cause"), lines)
        }
        assertEquals(emptyList<String>(), access.trail)
    }
}

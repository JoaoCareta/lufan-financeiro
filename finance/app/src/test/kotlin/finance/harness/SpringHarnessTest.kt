package finance.harness

import finance.Demo
import finance.shared.adapters.persistence.one
import finance.shared.web.SignedInRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestContextManager
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

private const val SCAN = "/api/ensaio/varredura"
private const val UNUSED_KEY = "/api/ensaio/chave-sem-uso"
private const val PER_ROW = "/api/ensaio/linha-a-linha"

/**
 * Prova que o `META-INF/spring.factories` liga o [QueryChecks] e o [RaceRoutes]: sem isto, um nome errado ali deixaria todos os
 * testes verdes sem conferir leitura nem corrida nenhuma.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(SpringHarnessTest.Probe::class)
class SpringHarnessTest @Autowired constructor(private val mvc: MockMvc) {
    private val listeners = TestContextManager(javaClass).testExecutionListeners

    private fun read(path: String) = mvc.get(path) { with(Demo.token(Demo.reader)) }.andExpect { status { isOk() } }

    @Test fun anUnlimitedReadFailsTheClassThatMadeIt() {
        val checks = listeners.filterIsInstance<QueryChecks>().single()
        fun refusal(path: String): String {
            read(path)
            return assertThrows<AssertionError> { checks.afterTestClass(TestContextManager(javaClass).testContext) }.message.orEmpty()
        }
        assertTrue("access_audit: select count(*)" in refusal(SCAN))
        assertTrue("access_audit: (sem usar ix_access_audit_company_id_id" in refusal(UNUSED_KEY))
        assertTrue("GET $PER_ROW repete select name from account" in refusal(PER_ROW))
    }

    @Test fun aRaceHearsTheRoutesOfItsThreads() {
        assertEquals(1, listeners.count { it is RaceRoutes })
        val route = "/api/me/context"
        read(route)
        assertEquals(emptySet<String>(), RaceRoutes.raced)
        assertEquals(listOf(200), mvc.race(Demo.token(Demo.reader), Command(HttpMethod.GET, route)))
        assertEquals(setOf("GET $route"), RaceRoutes.raced)
    }

    /** As três leituras que a integração reprova. Dentro da classe de teste, ficam fora dos outros contextos. */
    @RestController
    class Probe(private val db: JdbcTemplate) {
        @SignedInRoute
        @GetMapping(SCAN)
        fun scan(): Int = db.one("select count(*) from access_audit where reason='ensaio'", Int::class.java)

        /** O número comparado com a coluna de texto: a chave da empresa serviria, e o banco não consegue usá-la. */
        @SignedInRoute
        @GetMapping(UNUSED_KEY)
        fun unusedKey(): Int = db.one("select count(*) from access_audit where company_id=0 and reason='ensaio'", Int::class.java)

        @SignedInRoute
        @GetMapping(PER_ROW)
        fun perRow(): List<String> = listOf(Demo.administrator, Demo.reader, Demo.restricted)
            .map { db.one("select name from account where id=?", String::class.java, it) }
    }
}

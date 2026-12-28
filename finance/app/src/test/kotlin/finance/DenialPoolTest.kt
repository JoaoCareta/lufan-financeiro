package finance

import finance.harness.Command
import finance.harness.race
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import java.util.UUID

/**
 * A negativa é gravada depois que o comando devolveu a conexão. Se ela pedisse a segunda com a primeira na mão, tantas negativas
 * quantas as conexões do pool esperariam umas pelas outras: com duas conexões, a maior parte deste lote falharia ou ficaria fora do
 * histórico. O teste grava de verdade, num grupo só dele.
 *
 * A espera por uma conexão é de 20 s só aqui, e não os 5 s da aplicação: numa máquina cheia, a fila de 36 pedidos sobre duas
 * conexões passa de 5 s sem ninguém travado. Quem espera pela conexão do outro não sai nem em 20 s, e o teste reprova.
 */
@SpringBootTest(properties = ["spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.connection-timeout=20000"])
@AutoConfigureMockMvc
class DenialPoolTest @Autowired constructor(private val mvc: MockMvc, private val db: JdbcTemplate) {
    private val company = "negativas-${UUID.randomUUID()}"

    @Test fun simultaneousDenialsNeverWaitForEachOther() {
        db.createGroup(company)
        for (id in listOf(company, "$company-b")) db.createCompany(id, company)
        val member = db.createAccount(company).also { db.join(company, it) }
        val manager = db.createAccount(company).also { db.join(company, it, administrator = true) }
        val shared = db.createAccount(company).also { db.join(company, it) }.also { db.join("$company-b", it) }
        val unknown = UUID.randomUUID()
        val administration = "/api/companies/$company/administration"
        val edit = """{"name":"Outra","login":"login-$shared","email":"","temporaryPassword":null,"administrator":false,""" +
            """"profileId":null,"rules":[],"revision":1}"""
        val denials = listOf(
            Command(HttpMethod.GET, administration, actor = Demo.token(member)),
            Command(HttpMethod.GET, "/api/me/context", actor = Demo.token(unknown)),
            // Negada com o comando já aberto: a pessoa também é de uma empresa que o gerente não administra.
            Command(HttpMethod.PUT, "$administration/people/$shared", edit, Demo.token(manager)),
        )

        val rounds = List(ROUNDS) { denials }.flatten()
        assertEquals(List(rounds.size) { 403 }, mvc.race(Demo.token(member), *rounds.toTypedArray()))
        for (actor in listOf(member, unknown, manager)) {
            val counted = db.one("select sum(occurrences) from access_audit where result='denied' and actor=?", Int::class.java, actor)
            assertEquals(ROUNDS, counted)
        }
    }

    private companion object {
        const val ROUNDS = 12
    }
}

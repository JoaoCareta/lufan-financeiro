package finance

import com.zaxxer.hikari.HikariDataSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import javax.sql.DataSource

/** O `main` que o servidor executa sobe a aplicação inteira, pronta para atender. */
@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
class ApplicationTest @Autowired constructor(private val mvc: MockMvc, private val dataSource: DataSource) {
    @Test fun theMainFunctionStartsAReadyApplication() {
        mvc.get("/api/ready").andExpect {
            status { isOk() }
            jsonPath("$.ready") { value(true) }
        }
    }

    /** Sem banco, quem espera uma conexão recebe a falha em 5 s, e não nos 30 s do padrão. */
    @Test fun aMissingDatabaseIsToldInSeconds() {
        val pool = dataSource.unwrap(HikariDataSource::class.java)
        assertEquals(5000L to 3000L, pool.connectionTimeout to pool.validationTimeout)
    }
}

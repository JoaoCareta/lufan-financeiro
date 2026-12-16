package finance

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

/** O `main` que o servidor executa sobe a aplicação inteira, pronta para atender. */
@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
class ApplicationTest @Autowired constructor(private val mvc: MockMvc) {
    @Test fun theMainFunctionStartsAReadyApplication() {
        mvc.get("/api/ready").andExpect {
            status { isOk() }
            jsonPath("$.ready") { value(true) }
        }
    }
}

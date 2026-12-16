package finance

import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.shared.kernel.CompanyId
import finance.shared.web.currentActor
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * O campo protegido só sai para quem tem a permissão dele, lida a cada pedido. A rota que projeta devolve o registro sem o
 * campo; a que devolve o registro completo recusa quem não vê todos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(CompanyFieldProjectionTest.Probe::class)
class CompanyFieldProjectionTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate) {
    private val company = "projecao-${UUID.randomUUID()}"

    private fun answers(route: String, account: UUID, status: Int, contact: String? = null) {
        mvc.get("/api/companies/$company/projection-probe/$route") { with(Demo.token(account)) }.andExpect {
            status { isEqualTo(status) }
            if (status == 200) {
                jsonPath("$.name") { value("Papelaria") }
                jsonPath("$.contact") { value(contact) }
            }
        }
    }

    @Test fun aProtectedFieldIsProjectedAndAWholeRecordIsRefused() {
        db.createCompany(company)
        val account = db.createAccount()
        for (route in listOf("projected", "whole")) answers(route, account, 403)
        db.join(company, account)
        for (route in listOf("projected", "whole")) answers(route, account, 403)
        db.allow(company, account, Permission.PARTIES_OPEN)
        answers("projected", account, 200)
        answers("whole", account, 403)
        db.allow(company, account, Permission.PARTIES_CONTACTS)
        for (route in listOf("projected", "whole")) answers(route, account, 200, "contato")
        for (route in listOf("projected", "whole")) answers(route, Demo.administrator, 403)
    }

    /** Duas rotas de ensaio com o mesmo registro. Dentro da classe de teste, ficam fora dos outros contextos. */
    @RestController
    @RequestMapping("/api/companies/{company}/projection-probe")
    @CompanyRoutes(CompanyModule.PARTIES)
    class Probe(private val authorizer: Authorizer) {
        @ScopedProjection
        @GetMapping("/projected")
        fun projected(@PathVariable company: String): Map<String, String?> {
            val scope = authorizer.scope(currentActor(), Permission.PARTIES_OPEN, CompanyId(company))
            return record("contato".takeIf { scope.allowsField(Permission.PARTIES_CONTACTS) })
        }

        @RequiresAction(Permission.PARTIES_OPEN)
        @GetMapping("/whole")
        fun whole(access: CompanyAccess): Map<String, String?> {
            check(access.actorName.isNotEmpty())
            return record("contato")
        }

        private fun record(contact: String?) = mapOf("name" to "Papelaria", "contact" to contact)
    }
}

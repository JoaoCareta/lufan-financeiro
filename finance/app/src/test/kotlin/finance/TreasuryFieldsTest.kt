package finance

import finance.access.api.Permission
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/** Os saldos só saem para quem tem a permissão deles, lida a cada pedido. Quem não a tem vê as contas, mas não o extrato, e não grava. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TreasuryFieldsTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val company = "saldos-${UUID.randomUUID()}"

    /** O que sai para quem só consulta. O campo novo da conta entra aqui, se for aberto. */
    private val open = setOf("id", "name", "kind", "bank", "branch", "accountNumber", "openedOn", "active", "revision")

    private fun call(account: UUID, method: HttpMethod, route: String, status: Int): JsonNode {
        val answer = mvc.request(method, "/api/companies/$company/treasury$route") { with(Demo.token(account)) }.andReturn().response
        assertEquals(status, answer.status, "$method $route")
        return json.readTree(answer.getContentAsString(Charsets.UTF_8).ifEmpty { "null" })
    }

    private fun filled(record: JsonNode) = record.properties().filterNot { it.value.isNull }.map { it.key }.toSet()

    @Test fun balancesLeaveOnlyForWhoMaySeeThem() {
        db.createCompany(company)
        val id = db.openFinancialAccount(company, "Banco", "500.00")
        db.update("update financial_account set kind='bank',bank='Banco',branch='1',account_number='2' where id=?", id)
        val person = db.createAccount().also { db.join(company, it, Permission.TREASURY_WRITE, Permission.TREASURY_TRANSFER) }
        fun accounts(status: Int = 200) = call(person, HttpMethod.GET, "/accounts", status)
        val whole = listOf(
            HttpMethod.GET to "/accounts/$id/statement",
            HttpMethod.POST to "/accounts",
            HttpMethod.PUT to "/accounts/$id",
            HttpMethod.POST to "/transfers",
            HttpMethod.POST to "/transfers/$id/reversal",
        )
        accounts(403)
        db.allow(company, person, Permission.TREASURY_OPEN)
        val closed = accounts()
        assertEquals(setOf("items"), filled(closed))
        val shown = filled(closed["items"].single())
        assertEquals(open, shown, "precisam da permissão dos saldos e saíram sem ela: ${shown - open}")
        // A negativa vem antes da leitura do corpo, que aqui falta.
        for ((method, route) in whole) call(person, method, route, 403)
        db.allow(company, person, Permission.TREASURY_BALANCES)
        val seen = accounts()
        assertEquals(
            listOf("500.00", "500.00", "500.00"),
            listOf(seen["total"], seen["items"][0]["opening"], seen["items"][0]["balance"]).map {
                it.stringValue()
            },
        )
        assertEquals(seen["items"][0].propertyNames().toSet(), filled(seen["items"][0]), "preencha o campo novo na conta deste teste")
        for ((method, route) in whole) call(person, method, route, if (method == HttpMethod.GET) 200 else 400)
    }
}

package finance

import finance.access.api.Permission
import finance.harness.Command
import finance.harness.Races
import finance.harness.raceAnswers
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.util.UUID

/**
 * Cada comando da tesouraria corre contra uma repetição ou um rival. Cada teste abre um grupo e uma empresa só seus e grava de
 * verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TreasuryRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val writer = UUID.randomUUID()
    private val company = "corrida-$writer"

    @BeforeEach fun company() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Tesouraria", writer)
        db.join(company, writer, *Permission.entries.filter { it.module == "treasury" }.toTypedArray())
    }

    private fun command(method: HttpMethod, route: String, body: Map<String, Any?>) =
        Command(method, "/api/companies/$company/treasury$route", json.writeValueAsString(body))

    private fun transfer(from: UUID, to: UUID) = command(
        HttpMethod.POST,
        "/transfers",
        mapOf(
            "requestId" to UUID.randomUUID(),
            "fromAccountId" to from,
            "toAccountId" to to,
            "date" to "2026-01-20",
            "amount" to "10.00",
            "description" to "Reforço",
        ),
    )

    private fun reversal(transfer: String) = command(
        HttpMethod.POST,
        "/transfers/$transfer/reversal",
        mapOf("requestId" to UUID.randomUUID(), "date" to "2026-01-21"),
    )

    private fun account(name: String) = mapOf(
        "name" to name,
        "kind" to "cash",
        "bank" to null,
        "branch" to null,
        "accountNumber" to null,
        "openedOn" to "2026-01-10",
        "opening" to "0",
        "overdrawn" to false,
    )

    private fun edit(id: UUID, name: String, active: Boolean = true) =
        command(HttpMethod.PUT, "/accounts/$id", account(name) + mapOf("active" to active, "revision" to 1))

    /** O status e o corpo de cada resposta, com a que deu certo primeiro. */
    private fun answers(vararg commands: Command): List<Pair<Int, JsonNode>> =
        mvc.raceAnswers(Demo.token(writer), *commands).sortedBy { it.status }
            .map { it.status to json.readTree(it.getContentAsString(Charsets.UTF_8)) }

    private fun refusal(answer: Pair<Int, JsonNode>) = answer.first to answer.second["error"]?.stringValue()

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    /** O mesmo pedido enviado duas vezes ao mesmo tempo, como em dois cliques, grava uma vez só, e os dois recebem o que ele gravou. */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/treasury/accounts",
        "POST /api/companies/{company}/treasury/transfers",
        "POST /api/companies/{company}/treasury/transfers/{id}/reversal",
    )
    fun oneRequestSentTwiceMovesTheCashOnce() {
        val (bank, safe) = listOf("Banco", "Caixa").map { db.openFinancialAccount(company, it) }
        fun twice(request: Command): JsonNode {
            val (first, second) = answers(request, request)
            assertEquals(200 to 200, first.first to second.first, NO_LOCK)
            assertEquals(first.second, second.second)
            return first.second
        }
        twice(command(HttpMethod.POST, "/accounts", account("Cofre") + ("requestId" to UUID.randomUUID())))
        val made = twice(transfer(bank, safe))
        assertEquals(listOf(3, 1, 2), listOf(count("financial_account"), count("treasury_transfer"), count("cash_movement")))
        twice(reversal(made["id"].stringValue()))
        assertEquals(listOf(2, 4), listOf(count("treasury_transfer"), count("cash_movement")))
    }

    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/treasury/transfers/{id}/reversal")
    fun twoReversalsLeaveOne() {
        val (bank, safe) = listOf("Banco", "Caixa").map { db.openFinancialAccount(company, it) }
        val made = answers(transfer(bank, safe)).single().second["id"].stringValue()
        val (saved, refused) = answers(reversal(made), reversal(made))
        assertEquals(200, saved.first)
        assertEquals(409 to "Esta transferência já foi estornada.", refusal(refused), NO_LOCK)
        assertEquals(4, count("cash_movement"))
    }

    /** Quem chega primeiro vence: a conta fica inativa e zerada, ou ativa com o saldo. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/treasury/accounts/{id}", "POST /api/companies/{company}/treasury/transfers")
    fun anInactiveAccountNeverGetsATransfer() {
        val bank = db.openFinancialAccount(company, "Banco")
        repeat(4) {
            val safe = db.openFinancialAccount(company, "Caixa $it")
            val (saved, refused) = answers(edit(safe, "Caixa $it", active = false), transfer(bank, safe))
            assertEquals(200, saved.first)
            val active = db.one("select active from financial_account where id=?", Boolean::class.java, safe)
            val balance = db.one("select coalesce(sum(amount),0) from cash_movement where account_id=?", BigDecimal::class.java, safe)
            val expected = if (active) {
                409 to "Zere o saldo antes de inativar a conta."
            } else {
                400 to "A conta Caixa $it está inativa."
            }
            assertEquals(expected, refusal(refused), NO_LOCK)
            assertEquals(if (active) 10 else 0, balance.toInt())
        }
    }

    /** Duas pessoas editam o que leram juntas: uma grava, e a outra é avisada em vez de desfazer a edição da primeira. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/treasury/accounts/{id}")
    fun twoEditsOfOneRevisionLeaveOne() {
        val account = db.openFinancialAccount(company, "Caixa")
        val (saved, refused) = answers(edit(account, "A"), edit(account, "B"))
        assertEquals(200, saved.first)
        assertEquals(409 to "Este cadastro mudou; recarregue antes de salvar.", refusal(refused), NO_LOCK)
        val stored = db.one("select concat(name,' ',revision) from financial_account where id=?", String::class.java, account)
        assertEquals(saved.second["name"].stringValue() + " 2", stored)
    }

    private companion object {
        const val NO_LOCK = "o segundo pedido não esperou o primeiro: o comando trava a empresa com `companies.lock` antes de ler"
    }
}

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
import java.util.UUID

/**
 * Liquidar e estornar correm contra uma repetição ou um rival, nas duas naturezas. Cada teste abre um grupo e uma empresa só seus e grava
 * de verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SettlementRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    private val writer = UUID.randomUUID()
    private val company = "corrida-$writer"
    private lateinit var bank: UUID

    /** Um título de 100,00 de cada natureza, pelo endereço dele. */
    private lateinit var titles: List<String>

    @BeforeEach fun company() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Financeiro", writer)
        db.join(company, writer, *Permission.entries.filter { it.module in setOf("payables", "receivables") }.toTypedArray())
        bank = db.openFinancialAccount(company, "Banco", "500.00")
        titles = issued()
    }

    private fun issued() = listOf("payables" to ("supplier" to "expense"), "receivables" to ("customer" to "revenue"))
        .map { (route, cited) ->
            val name = UUID.randomUUID().toString()
            val body = mapOf(
                "requestId" to UUID.randomUUID(),
                "installments" to 1,
                "partyId" to db.addParty(company, name, cited.first),
                "accountId" to db.addChartAccount(company, cited.second, name),
                "description" to "Título",
                "document" to null,
                "note" to null,
                "competence" to "2027-01",
                "dueDate" to "2027-01-31",
                "amount" to "100.00",
            )
            "$route/${answers(command(route, body)).single().second["title"]["id"].stringValue()}"
        }

    private fun command(route: String, body: Map<String, Any?>) =
        Command(HttpMethod.POST, "/api/companies/$company/$route", json.writeValueAsString(body))

    private fun settle(title: String, principal: String) = command(
        "$title/settlements",
        mapOf(
            "requestId" to UUID.randomUUID(),
            "date" to "2026-01-20",
            "principal" to principal,
            "interest" to "0",
            "fine" to "0",
            "discount" to "0",
            "accountId" to bank,
            "method" to "pix",
        ),
    )

    private fun reverse(title: String, settlement: String) = command(
        "$title/settlements/$settlement/reversal",
        mapOf("requestId" to UUID.randomUUID(), "date" to "2026-01-21", "reason" to "Erro"),
    )

    /** O status e o corpo de cada resposta, com a que deu certo primeiro. */
    private fun answers(vararg commands: Command): List<Pair<Int, JsonNode>> =
        mvc.raceAnswers(Demo.token(writer), *commands).sortedBy { it.status }
            .map { it.status to json.readTree(it.getContentAsString(Charsets.UTF_8)) }

    private fun settled(title: String, principal: String) =
        answers(settle(title, principal)).single().second["settlements"][0]["id"].stringValue()

    private fun refusal(answer: Pair<Int, JsonNode>) = answer.first to answer.second["error"]?.stringValue()

    private fun balance(title: String) = db.one(
        "select concat(balance) from title where company_id=? and id=?",
        String::class.java,
        company,
        title.substringAfter('/'),
    )

    /** Os lançamentos no caixa das liquidações deste título e dos estornos delas. */
    private fun movements(title: String) = db.one(
        """select count(*) from cash_movement m join title_settlement s on s.company_id=m.company_id and s.id in (m.id,m.reverses_id)
            where m.company_id=? and s.title_id=?""",
        Int::class.java,
        company,
        title.substringAfter('/'),
    )

    /** Duas pessoas liquidam mais da metade ao mesmo tempo: só cabe uma, e a outra lê o saldo que sobrou. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/payables/{id}/settlements", "POST /api/companies/{company}/receivables/{id}/settlements")
    fun twoSettlementsNeverPassTheBalance() {
        for (title in titles) {
            val (saved, refused) = answers(settle(title, "60.00"), settle(title, "60.00"))
            assertEquals(200, saved.first)
            assertEquals(400 to "Informe o principal de até R$ 40,00.", refusal(refused), NO_LOCK)
            assertEquals("40.00" to 1, balance(title) to movements(title))
        }
    }

    /** O mesmo pedido enviado duas vezes ao mesmo tempo, como em dois cliques, vale uma vez, e os dois recebem a mesma ficha. */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/payables/{id}/settlements",
        "POST /api/companies/{company}/receivables/{id}/settlements",
        "POST /api/companies/{company}/payables/{id}/settlements/{settlement}/reversal",
        "POST /api/companies/{company}/receivables/{id}/settlements/{settlement}/reversal",
    )
    fun oneRequestSentTwiceCountsOnce() {
        fun twice(request: Command): JsonNode {
            val (first, second) = answers(request, request)
            assertEquals(200 to 200, first.first to second.first, NO_LOCK)
            assertEquals(first.second, second.second)
            return first.second
        }
        for (title in titles) {
            val made = twice(settle(title, "60.00"))["settlements"][0]["id"].stringValue()
            assertEquals("40.00" to 1, balance(title) to movements(title))
            twice(reverse(title, made))
            assertEquals("100.00" to 2, balance(title) to movements(title))
        }
    }

    /** Quem chega primeiro vence: o título fica com a liquidação e em aberto, ou cancelado e sem ela. */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/payables/{id}/settlements",
        "POST /api/companies/{company}/receivables/{id}/settlements",
        "POST /api/companies/{company}/payables/{id}/cancellation",
        "POST /api/companies/{company}/receivables/{id}/cancellation",
    )
    fun aSettlementAndACancellationNeverBothHold() {
        for (title in titles + issued()) {
            val cancel = command("$title/cancellation", mapOf("reason" to "Erro", "revision" to 1))
            val (saved, refused) = answers(cancel, settle(title, "60.00"))
            assertEquals(200, saved.first)
            val cancelled = saved.second["title"]["status"].stringValue() == "cancelled"
            val error = if (cancelled) "Este título foi cancelado." else "Estorne as liquidações antes de cancelar."
            assertEquals(409 to error, refusal(refused), NO_LOCK)
            assertEquals(if (cancelled) "100.00" to 0 else "40.00" to 1, balance(title) to movements(title))
        }
    }

    /** A recusa é a da regra, e não a da chave única do banco: quem perdeu sabe que a liquidação já foi estornada. */
    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/payables/{id}/settlements/{settlement}/reversal",
        "POST /api/companies/{company}/receivables/{id}/settlements/{settlement}/reversal",
    )
    fun twoReversalsLeaveOne() {
        for (title in titles) {
            val made = settled(title, "60.00")
            val (saved, refused) = answers(reverse(title, made), reverse(title, made))
            assertEquals(200, saved.first)
            assertEquals(409 to "Esta liquidação já foi estornada.", refusal(refused), NO_LOCK)
            assertEquals("100.00" to 2, balance(title) to movements(title))
        }
    }

    private companion object {
        const val NO_LOCK = "o segundo pedido não esperou o primeiro: o comando trava a empresa com `companies.lock` antes de ler"
    }
}

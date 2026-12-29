package finance

import finance.access.api.Permission
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.treasury.api.Cash
import finance.treasury.api.CashEntry
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import finance.treasury.api.TreasuryChanged
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.sql.SQLException
import java.time.LocalDate
import java.util.UUID

private const val STALE = "Este cadastro mudou; recarregue antes de salvar."

/** A tesouraria pela rota: as contas, as transferências e o extrato. Cada teste abre um grupo com duas empresas. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class TreasuryTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper, val cash: Cash) {
    private val company = "caixa-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val writer = UUID.randomUUID()

    @BeforeEach fun companies() {
        db.createGroup(company)
        db.createAccount(company, "Tesouraria", writer)
        val rights = Permission.entries.filter { it.module == "treasury" }.toTypedArray()
        for (id in listOf(company, sibling)) {
            db.createCompany(id, company)
            db.join(id, writer, *rights)
        }
    }

    private fun call(method: HttpMethod, route: String, body: Map<String, Any?>? = null, company: String = this.company) =
        mvc.request(method, "/api/companies/$company/treasury$route") {
            with(Demo.token(writer))
            header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
            if (body != null) {
                contentType = APPLICATION_JSON
                content = json.writeValueAsString(body)
            }
        }

    private fun post(route: String, body: Map<String, Any?>, company: String = this.company) = call(HttpMethod.POST, route, body, company)

    private fun put(account: UUID, body: Map<String, Any?>, company: String = this.company) =
        call(HttpMethod.PUT, "/accounts/$account", body, company)

    private fun get(route: String) = call(HttpMethod.GET, route)

    private fun ResultActionsDsl.refuses(status: Int, error: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    private fun newAccount(name: String, vararg changes: Pair<String, Any?>) = mapOf(
        "requestId" to UUID.randomUUID(),
        "name" to name,
        "kind" to "cash",
        "bank" to null,
        "branch" to null,
        "accountNumber" to null,
        "openedOn" to "2026-01-10",
        "opening" to "100.00",
        "overdrawn" to false,
    ) + changes

    private fun edit(name: String, vararg changes: Pair<String, Any?>) =
        newAccount(name) - "requestId" + mapOf("active" to true, "revision" to 1) + changes

    private fun transfer(from: UUID, to: UUID, amount: String, date: String = "2026-01-20") = mapOf(
        "requestId" to UUID.randomUUID(),
        "fromAccountId" to from,
        "toAccountId" to to,
        "date" to date,
        "amount" to amount,
        "description" to "Reforço",
    )

    private fun reversal(date: String = "2026-01-21") = mapOf("requestId" to UUID.randomUUID(), "date" to date)

    private fun id(record: JsonNode): UUID = UUID.fromString(record["id"].stringValue())

    private fun total() = get("/accounts").body()["total"].stringValue()

    private fun balances() = get("/accounts").body()["items"].values().associate { it["name"].stringValue() to it["balance"].stringValue() }

    private fun statement(account: UUID, from: String = "2026-01-01", until: String = "2026-01-31", after: String? = null) =
        get("/accounts/$account/statement?from=$from&until=$until${after?.let { "&after=$it" }.orEmpty()}").body()

    private fun texts(page: JsonNode, field: String) = page["items"].values().map { it[field].stringValue() }

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    /** O que o histórico diz do [record], na ordem. */
    private fun history(record: UUID) = db.queryForList(
        "select concat(action,' ',reason) from access_audit where company_id=? and target=? order by id",
        String::class.java,
        company,
        "$company/$record",
    )

    private fun record(account: UUID, day: Int, amount: String, flow: Flow = Flow.INFLOW): MovementId {
        val id = MovementId(UUID.randomUUID())
        val date = LocalDate.of(2026, 1, day)
        cash.record(
            CompanyId(company),
            CashEntry(id, FinancialAccountId(account), date, flow, Money.of(amount.toBigDecimal()), "Venda"),
        )
        return id
    }

    /** O cadastro volta inteiro, na ordem alfabética, e a conta de outra empresa não existe nesta. */
    @Test fun anAccountIsRegisteredListedAndEdited() {
        val bank = mapOf("kind" to "bank", "bank" to " Banco ", "branch" to "0001", "accountNumber" to "1-2")
        val request = newAccount(" Corrente ", "opening" to "24.62", "overdrawn" to true) + bank
        val created = post("/accounts", request).body()
        val expected = mapOf(
            "id" to id(created),
            "name" to "Corrente",
            "kind" to "bank",
            "bank" to "Banco",
            "branch" to "0001",
            "accountNumber" to "1-2",
            "openedOn" to "2026-01-10",
            "opening" to "-24.62",
            "balance" to "-24.62",
            "active" to true,
            "revision" to 1,
        )
        assertEquals(json.valueToTree<JsonNode>(expected), created)
        assertEquals(created, post("/accounts", request).body())
        post("/accounts", request + ("name" to "Outra")).refuses(409, STALE)
        post("/accounts", newAccount("CORRENTE")).refuses(409, "Já existe uma conta com este nome.")
        val safe = post("/accounts", newAccount("Água e café")).body()
        assertEquals(mapOf("Água e café" to "100.00", "Corrente" to "-24.62"), balances())
        assertEquals(listOf(safe, created), get("/accounts").body()["items"].values().toList())
        assertEquals("75.38", total())
        val edited = put(id(created), edit("Cofre", "opening" to "0", "active" to false)).body()
        val closed = mapOf("name" to "Cofre", "kind" to "cash", "bank" to null, "branch" to null, "accountNumber" to null)
        val zeroed = mapOf("opening" to "0.00", "balance" to "0.00", "active" to false, "revision" to 2)
        assertEquals(json.valueToTree<JsonNode>(expected + closed + zeroed), edited)
        put(id(created), edit("Cofre"), sibling).refuses(404, "Conta não encontrada.")
        assertEquals(0, call(HttpMethod.GET, "/accounts", company = sibling).body()["items"].size())
    }

    @Test fun aTransferMovesBothBalancesAndItsReversalReturnsThem() {
        val bank = db.openFinancialAccount(company, "Banco", "500.00")
        val safe = db.openFinancialAccount(company, "Caixa")
        val request = transfer(bank, safe, "120")
        val made = post("/transfers", request).body()
        val expected = request - "requestId" + mapOf("id" to id(made), "amount" to "120.00", "reversesId" to null)
        assertEquals(json.valueToTree<JsonNode>(expected), json.valueToTree<JsonNode>(expected.mapValues { (key, _) -> made[key] }))
        assertEquals(mapOf("Banco" to "380.00", "Caixa" to "120.00"), balances())
        val undone = post("/transfers/${id(made)}/reversal", reversal()).body()
        assertEquals(
            listOf(safe, bank, id(made)),
            listOf("fromAccountId", "toAccountId", "reversesId").map {
                UUID.fromString(undone[it].stringValue())
            },
        )
        assertEquals("2026-01-21" to "120.00", undone["date"].stringValue() to undone["amount"].stringValue())
        assertEquals(mapOf("Banco" to "500.00", "Caixa" to "0.00"), balances())
        for ((account, opening, flows) in listOf(
            Triple(bank, "500.00", listOf("outflow", "inflow")),
            Triple(safe, "0.00", listOf("inflow", "outflow")),
        )) {
            val page = statement(account)
            assertEquals(flows, texts(page, "flow"))
            assertEquals(listOf("120.00", "120.00"), texts(page, "amount"))
            assertEquals(listOf(id(made), id(undone)).map { it.toString() }, texts(page, "transferId"))
            assertEquals(listOf(opening, opening), listOf(page["previous"].stringValue(), page["closing"].stringValue()))
            val (first, second) = page["items"].values().toList()
            assertEquals(first["id"], second["reversesId"])
            assertEquals(second["id"], first["reversedById"])
            assertTrue(first["reversesId"].isNull && second["reversedById"].isNull)
        }
        val audited = db.queryForList(
            "select concat(action,' ',reason) from access_audit where company_id=? and target=? order by id",
            String::class.java,
            company,
            "$company/${id(made)}",
        )
        val steps = listOf("treasury.transfer.create Data 2026-01-20", "treasury.transfer.reverse Data 2026-01-21")
        assertEquals(steps, audited)
        post("/transfers/${id(made)}/reversal", reversal()).refuses(409, "Esta transferência já foi estornada.")
        post("/transfers/${id(undone)}/reversal", reversal()).refuses(409, "Um estorno não pode ser estornado.")
        post("/transfers/${id(made)}/reversal", reversal(), sibling).refuses(404, "Transferência não encontrada.")
    }

    /** As contas do corpo são as da empresa: a de outra não se escolhe, nem existe. */
    @Test fun aTransferIsRefusedByItsAccounts() {
        val bank = db.openFinancialAccount(company, "Banco", "500.00")
        val closed = db.openFinancialAccount(company, "Antiga", active = false)
        val foreign = db.openFinancialAccount(sibling, "Alheia")
        for (unknown in listOf(foreign, UUID.randomUUID())) {
            post("/transfers", transfer(bank, unknown, "1")).refuses(400, "Escolha uma conta da empresa.")
        }
        post("/transfers", transfer(bank, bank, "1")).refuses(400, "Escolha duas contas diferentes.")
        post("/transfers", transfer(bank, closed, "1")).refuses(400, "A conta Antiga está inativa.")
        assertEquals(listOf(0, 0), listOf(count("treasury_transfer"), count("cash_movement")))
    }

    @Test fun theRunningBalanceContinuesAcrossPagesOfOneDay() {
        val account = db.openFinancialAccount(company, "Caixa", "10.00")
        repeat(101) { record(account, 15, "1") }
        val first = statement(account)
        assertEquals(100, first["items"].size())
        assertEquals("11.00" to "110.00", texts(first, "balance").let { it.first() to it.last() })
        val second = statement(account, after = first["next"].stringValue())
        assertEquals(listOf("111.00"), texts(second, "balance"))
        assertEquals("110.00", second["previous"].stringValue())
        assertTrue(second["next"].isNull)
        assertEquals(listOf("111.00", "111.00"), listOf(first, second).map { it["closing"].stringValue() })
        get("/accounts/$account/statement?after=x").refuses(400, "Página inválida.")
        get("/accounts/${UUID.randomUUID()}/statement").refuses(404, "Conta não encontrada.")
    }

    /** A ordem é a do dia, e não a de chegada: o lançamento do dia 20, gravado antes de todos, fica para a segunda página. */
    @Test fun thePagesFollowTheDayAndNotTheArrival() {
        val account = db.openFinancialAccount(company, "Caixa")
        record(account, 20, "7")
        repeat(100) { record(account, 15, "1") }
        val first = statement(account)
        assertEquals(List(100) { "2026-01-15" }, texts(first, "date"))
        val second = statement(account, after = first["next"].stringValue())
        assertEquals(listOf("2026-01-20" to "107.00"), texts(second, "date").zip(texts(second, "balance")))
    }

    /** O saldo no começo do período inclui o que veio antes dele, e o extrato só traz os dias pedidos. */
    @Test fun anOldReversalLeavesTheClosedMonthAlone() {
        val account = db.openFinancialAccount(company, "Caixa", "100.00")
        val sale = record(account, 10, "50")
        record(account, 12, "30.50", Flow.OUTFLOW)
        assertEquals("119.50", statement(account)["closing"].stringValue())
        cash.reverse(CompanyId(company), sale, MovementId(UUID.randomUUID()), LocalDate.of(2026, 2, 5))
        val january = statement(account)
        assertEquals("119.50", january["closing"].stringValue())
        assertEquals("2026-01-10" to "2026-01-31", january["from"].stringValue() to january["until"].stringValue())
        val february = statement(account, "2026-02-01", "2026-02-28")
        assertEquals(listOf("119.50", "69.50"), listOf(february["previous"].stringValue(), february["closing"].stringValue()))
        assertEquals(listOf("2026-02-05"), texts(february, "date"))
        val middle = statement(account, "2026-01-11", "2026-01-12")
        assertEquals(listOf("150.00", "119.50"), listOf(middle["previous"].stringValue(), middle["closing"].stringValue()))
        assertEquals(mapOf("Caixa" to "69.50"), balances())
    }

    /** Todo pedido deste teste leva `Accept-Language: pt-BR`, em que o Spring leria a data como `01/01/2026`. */
    @Test fun theStatementReadsIsoDatesInAnyLanguage() {
        val route = "/accounts/${db.openFinancialAccount(company, "Caixa")}/statement"
        get("$route?from=2026-01-01&until=2026-01-31").andExpect { status { isOk() } }
        get("$route?from=01/01/2026&until=2026-01-31").andExpect { status { isBadRequest() } }
        get("$route?from=2026-01-01&until=31/01/2026").andExpect { status { isBadRequest() } }
    }

    @Test fun theOpeningChangeEntersTheHistoryOnce() {
        val account = id(post("/accounts", newAccount("Caixa")).body())
        put(account, edit("Cofre")).body()
        assertEquals(emptyList<String>(), history(account))
        val change = edit("Cofre", "opening" to "80", "revision" to 2)
        val changed = put(account, change).body()
        assertEquals("80.00", changed["balance"].stringValue())
        assertEquals(changed, put(account, change).body())
        val lines = listOf("treasury.opening.change opening=100.00 → 80.00")
        assertEquals(lines, history(account))
        val overdrawn = arrayOf("opening" to "5", "overdrawn" to true, "openedOn" to "2026-01-09", "revision" to 3)
        put(account, edit("Cofre", *overdrawn)).body()
        assertEquals(lines + "treasury.opening.change opening=80.00 → -5.00;openedOn=2026-01-10 → 2026-01-09", history(account))
        record(account, 12, "1")
        put(account, edit("Cofre", "openedOn" to "2026-01-13", "revision" to 4))
            .refuses(409, "O saldo inicial não pode ser depois do primeiro movimento.")
    }

    /** Reativar e editar não entram. A edição que também zera o saldo inicial diz as duas coisas, cada uma uma vez. */
    @Test fun onlyTheDeactivationOfAnAccountEntersTheHistory() {
        val empty = db.openFinancialAccount(company, "Caixa")
        val opened = db.openFinancialAccount(company, "Cofre", "20.00")
        val closed = edit("Caixa", "opening" to "0", "active" to false)
        repeat(2) { put(empty, closed).body() }
        put(empty, closed + mapOf("name" to "Caixa antigo", "revision" to 2)).body()
        put(empty, closed + mapOf("name" to "Caixa antigo", "active" to true, "revision" to 3)).body()
        assertEquals(listOf("treasury.account.deactivate Revisão 2"), history(empty))
        repeat(2) { put(opened, edit("Cofre", "opening" to "0", "active" to false)).body() }
        val both = listOf("treasury.opening.change opening=20.00 → 0.00", "treasury.account.deactivate Revisão 2")
        assertEquals(both, history(opened))
    }

    @Test fun aRepeatedTransferMovesTheCashOnce(events: ApplicationEvents) {
        val bank = db.openFinancialAccount(company, "Banco", "500.00")
        val safe = db.openFinancialAccount(company, "Caixa")
        fun facts() = events.stream(TreasuryChanged::class.java).toList()
        val request = transfer(bank, safe, "120")
        val made = post("/transfers", request).body()
        assertEquals(made, post("/transfers", request).body())
        assertEquals(2, count("cash_movement"))
        assertEquals(listOf(TreasuryChanged(CompanyId(company))), facts())
        post("/transfers", request + ("amount" to "121")).refuses(409, STALE)
        val undo = reversal()
        val undone = post("/transfers/${id(made)}/reversal", undo).body()
        assertEquals(undone, post("/transfers/${id(made)}/reversal", undo).body())
        post("/transfers/${id(made)}/reversal", undo + ("date" to "2026-01-22")).refuses(409, STALE)
        assertEquals(4 to 2, count("cash_movement") to facts().size)
        // A chave do estorno não serve a uma transferência igual a ele.
        post("/transfers", transfer(safe, bank, "120", "2026-01-21") + ("requestId" to undo["requestId"])).refuses(409, STALE)
    }

    @Test fun aReversalMayLeaveAnInactiveAccountWithBalance() {
        val bank = db.openFinancialAccount(company, "Banco", "500.00")
        val safe = db.openFinancialAccount(company, "Caixa", "20.00")
        val made = post("/transfers", transfer(bank, safe, "500")).body()
        put(safe, edit("Caixa", "opening" to "20", "active" to false)).refuses(409, "Zere o saldo antes de inativar a conta.")
        put(bank, edit("Banco", "opening" to "500", "active" to false)).body()
        post("/transfers", transfer(safe, bank, "1")).refuses(400, "A conta Banco está inativa.")
        post("/transfers/${id(made)}/reversal", reversal()).body()
        assertEquals(mapOf("Banco" to "500.00", "Caixa" to "20.00"), balances())
        assertEquals("520.00", total())
    }

    /** O gatilho recusa a conta da API e a dona do esquema, com as linhas da demonstração. */
    @Test fun theLedgerRefusesUpdateAndDelete() {
        // A dona do esquema vem antes: a recusa à conta da API deixa a linha travada até o fim da transação deste teste.
        for (connection in listOf(schemaOwner(), db)) {
            for (table in listOf("cash_movement", "treasury_transfer")) {
                assertTrue(connection.one("select count(*) from $table where company_id=?", Int::class.java, Demo.COMPANY) > 0)
                for (change in listOf(
                    "update $table set description='Outra' where company_id=?",
                    "delete from $table where company_id=?",
                )) {
                    val refused = assertThrows<DataAccessException>(change) { connection.update(change, Demo.COMPANY) }
                    assertEquals("45000", (refused.rootCause as? SQLException)?.sqlState, change)
                }
            }
        }
    }
}

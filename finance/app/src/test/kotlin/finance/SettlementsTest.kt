package finance

import finance.access.api.Permission
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.titles.api.TitlesChanged
import jakarta.servlet.ServletException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.ConfigurableApplicationContext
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
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalApplicationListener
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.sql.SQLException
import java.util.UUID

private const val STALE = "Este cadastro mudou; recarregue antes de salvar."
private const val GONE = "Este título foi cancelado."
private const val REVERSED = "Esta liquidação já foi estornada."
private const val MISSING = "Liquidação não encontrada."
private const val FAILURE = "Falha de teste"

/**
 * Liquidar e estornar pela rota, com o título e o caixa conferidos juntos. Cada teste abre um grupo com duas empresas, e na primeira um
 * título a pagar e um a receber, de 100,00 cada, e uma conta com 500,00.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class SettlementsTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    @Autowired
    lateinit var events: ApplicationEvents

    @Autowired
    lateinit var context: ConfigurableApplicationContext

    private val company = "liquida-${UUID.randomUUID()}"
    private val sibling = "$company-b"
    private val writer = UUID.randomUUID()
    private lateinit var bank: UUID
    private lateinit var payable: String
    private lateinit var receivable: String

    @BeforeEach fun companies() {
        db.createGroup(company)
        db.createAccount(company, "Financeiro", writer)
        val rights = Permission.entries.filter { it.module in setOf("payables", "receivables", "treasury") }.toTypedArray()
        for (id in listOf(company, sibling)) {
            db.createCompany(id, company)
            db.join(id, writer, *rights)
        }
        bank = db.openFinancialAccount(company, "Banco", "500.00")
        payable = "payables/" + issue("payables", null, db.addChartAccount(company, "expense", "Aluguel"), "Aluguel")
        val customer = db.addParty(company, "Cliente", "customer")
        receivable = "receivables/" + issue("receivables", customer, db.addChartAccount(company, "revenue", "Vendas"), "Venda")
    }

    private fun call(method: HttpMethod, route: String, body: Map<String, Any?>?, company: String = this.company, by: UUID = writer) =
        mvc.request(method, "/api/companies/$company/$route") {
            with(Demo.token(by))
            header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR")
            if (body != null) {
                contentType = APPLICATION_JSON
                content = json.writeValueAsString(body)
            }
        }

    private fun post(route: String, body: Map<String, Any?>) = call(HttpMethod.POST, route, body)

    private fun get(route: String) = call(HttpMethod.GET, route, null).body()

    private fun ResultActionsDsl.refuses(status: Int, error: String): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode =
        json.readTree(andExpect { status { isOk() } }.andReturn().response.getContentAsString(Charsets.UTF_8))

    private fun issue(route: String, party: UUID?, account: UUID, description: String): String {
        val body = mapOf("requestId" to UUID.randomUUID(), "installments" to 1) + details(party, account, description)
        return post(route, body).body()["title"]["id"].stringValue()
    }

    private fun details(party: UUID?, account: UUID, description: String) = mapOf(
        "partyId" to party,
        "accountId" to account,
        "description" to description,
        "document" to null,
        "note" to null,
        "competence" to "2027-01",
        "dueDate" to "2027-01-31",
        "amount" to "100.00",
    )

    private fun settlement(principal: String, vararg changes: Pair<String, Any?>) = mapOf(
        "requestId" to UUID.randomUUID(),
        "date" to "2026-01-20",
        "principal" to principal,
        "interest" to "0",
        "fine" to "0",
        "discount" to "0",
        "accountId" to bank,
        "method" to "pix",
    ) + changes

    private fun reversal(vararg changes: Pair<String, Any?>) =
        mapOf("requestId" to UUID.randomUUID(), "date" to "2026-01-22", "reason" to "Conta errada") + changes

    private fun settle(title: String, principal: String, vararg changes: Pair<String, Any?>) =
        post("$title/settlements", settlement(principal, *changes)).body()

    /** A liquidação mais recente da ficha. */
    private fun last(record: JsonNode) = record["settlements"].values().last()["id"].stringValue()

    private fun state(record: JsonNode) = "${record["title"]["status"].stringValue()} ${record["title"]["balance"].stringValue()}"

    private fun statement() = get("treasury/accounts/$bank/statement?from=2026-01-01&until=2026-01-31")

    private fun lines() = statement()["items"].values().map { line ->
        listOf("date", "flow", "amount", "description").joinToString(" ") { line[it].stringValue() }
    }

    private fun closing() = statement()["closing"].stringValue()

    private fun count(table: String) = db.one("select count(*) from $table where company_id=?", Int::class.java, company)

    private fun counts() = listOf("title_settlement", "title_settlement_reversal", "cash_movement").map(::count)

    private fun history(title: String) = db.queryForList(
        "select concat(action,' ',reason) from access_audit where company_id=? and target=? and actor=? order by id",
        String::class.java,
        company,
        "$company/${title.substringAfter('/')}",
        writer.toString(),
    )

    private fun facts() = events.stream(TitlesChanged::class.java).toList()

    @Test fun aPayableLeavesTheCashAndAReceivableEnters() {
        val extras = arrayOf("interest" to "3", "fine" to "2.00", "discount" to "1.5", "method" to "boleto")
        val paid = settle(payable, "60", *extras)
        val expected = mapOf(
            "id" to last(paid),
            "date" to "2026-01-20",
            "principal" to "60.00",
            "interest" to "3.00",
            "fine" to "2.00",
            "discount" to "1.50",
            "cash" to "63.50",
            "account" to mapOf("id" to bank, "name" to "Banco", "active" to true),
            "method" to "boleto",
            "reversal" to null,
        )
        assertEquals(json.valueToTree<JsonNode>(listOf(expected)), paid["settlements"])
        assertEquals("open 40.00" to 1, state(paid) to paid["title"]["revision"].intValue())
        assertEquals(paid, get(payable))
        assertEquals("settled 0.00", state(settle(receivable, "100.00", "date" to "2026-01-21")))
        assertEquals(listOf("2026-01-20 outflow 63.50 Aluguel", "2026-01-21 inflow 100.00 Venda"), lines())
        assertEquals("536.50", closing())
        assertEquals(last(paid), statement()["items"][0]["id"].stringValue())
        assertEquals(listOf("titles.issue Revisão 1", "titles.settle Liquidação ${last(paid)}"), history(payable))
        assertEquals(List(4) { TitlesChanged(CompanyId(company)) }, facts())
    }

    /** As liquidações vêm na ordem do dia delas, e não na em que foram gravadas. */
    @Test fun theRecordListsTheSettlementsByDate() {
        settle(payable, "10", "date" to "2026-01-20")
        settle(payable, "20", "date" to "2026-01-15")
        val record = settle(payable, "30", "date" to "2026-01-20")
        assertEquals(listOf("20.00", "10.00", "30.00"), record["settlements"].values().map { it["principal"].stringValue() })
    }

    @Test fun aRefusalOfTheTreasuryLeavesNothingBehind() {
        val closed = db.openFinancialAccount(company, "Antiga", active = false)
        val foreign = db.openFinancialAccount(sibling, "Banco")
        val refused = mapOf(
            settlement("60", "accountId" to closed) to "A conta Antiga está inativa.",
            settlement("60", "accountId" to foreign) to "Escolha uma conta da empresa.",
            settlement("60", "date" to "2026-01-09") to "A data é anterior ao saldo inicial da conta Banco.",
        )
        for (title in listOf(payable, receivable)) {
            for ((body, error) in refused) post("$title/settlements", body).refuses(400, error)
            assertEquals("open 100.00" to 0, get(title).let { state(it) to it["settlements"].size() })
            assertEquals(listOf("titles.issue Revisão 1"), history(title))
        }
        assertEquals(listOf(0, 0, 0) to 2, counts() to facts().size)
    }

    /**
     * O dinheiro já foi gravado quando a falha vem, e nada fica: nem o movimento, nem a liquidação, nem o saldo, nem o histórico, nem o
     * fato. Falham, uma por vez, cada gravação depois da do caixa e o último passo antes de confirmar. Sem transação de teste: quem
     * desfaz é a do comando.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun aFailureAfterTheCashUndoesEverything() {
        val delivered = mutableListOf<Any>()
        listening(TransactionPhase.AFTER_COMMIT, delivered::add) {
            for (title in listOf(payable, receivable)) {
                undoes("$title/settlements", settlement("60"), "title_settlement", delivered)
                val route = "$title/settlements/${last(get(title))}/reversal"
                undoes(route, reversal(), "title_settlement_reversal", delivered)
            }
        }
    }

    /** Cada falha deixa tudo como estava, e o mesmo pedido, sem ela, vale: quem falhou foi o passo, e não o pedido. */
    private fun undoes(route: String, body: Map<String, Any?>, ledger: String, delivered: MutableList<Any>) {
        val title = route.substringBefore("/settlements")
        fun books() = listOf(get(title), counts(), history(title), closing(), delivered.toList())
        fun fails(step: String, before: List<Any>) {
            val failure = assertThrows<ServletException>(step) { post(route, body) }
            assertTrue(failure.rootCause?.message.orEmpty().contains(FAILURE), "$step: $failure")
            assertEquals(before, books(), step)
        }
        val before = books()
        for (step in listOf("insert on $ledger", "update on title", "insert on access_audit")) {
            schemaOwner().execute(
                "create trigger settlement_test_failure before $step for each row " +
                    "if new.company_id='$company' then signal sqlstate '45000' set message_text='$FAILURE'; end if",
            )
            try {
                fails(step, before)
            } finally {
                schemaOwner().execute("drop trigger settlement_test_failure")
            }
        }
        listening(TransactionPhase.BEFORE_COMMIT, { error(FAILURE) }) { fails("antes de confirmar", before) }
        post(route, body).body()
        assertEquals(before.last(), delivered.dropLast(1))
        assertEquals(TitlesChanged(CompanyId(company)), delivered.last())
    }

    /** Durante o [block], quem publica um fato chama o [listener] na [phase] da transação. */
    private fun listening(phase: TransactionPhase, listener: (Any) -> Unit, block: () -> Unit) {
        val added = TransactionalApplicationListener.forPayload(phase, listener)
        context.addApplicationListener(added)
        try {
            block()
        } finally {
            context.removeApplicationListener(added)
        }
    }

    @Test fun theSettlementIsRefusedByWhatItSays() {
        val route = "$payable/settlements"
        val balance = "Informe o principal de até R$ 100,00."
        for (principal in listOf("0", "100.01")) post(route, settlement(principal)).refuses(400, balance)
        post(route, settlement("60", "fine" to "1,00")).refuses(400, "Informe juros, multa e desconto com até duas casas decimais.")
        post(route, settlement("60", "discount" to "60"))
            .refuses(400, "O desconto precisa ser menor que a soma do principal, dos juros e da multa.")
        post(route, settlement("60", "date" to "2090-01-01")).refuses(400, "Informe uma data entre 01/01/2000 e hoje.")
        post(route, settlement("60", "method" to "cheque")).refuses(400, "Meio de pagamento desconhecido.")
        assertEquals(listOf(0, 0, 0), counts())
    }

    @Test fun theReversalReopensTheTitleAndReturnsTheCash() {
        for ((title, flows) in listOf(payable to listOf("outflow", "inflow"), receivable to listOf("inflow", "outflow"))) {
            val before = counts()
            val settled = settle(title, "100")
            assertEquals("settled 0.00", state(settled))
            val route = "$title/settlements/${last(settled)}/reversal"
            post(route, reversal("date" to "2026-01-19")).refuses(400, "O estorno não pode ser anterior à liquidação.")
            post(route, reversal("reason" to " ")).refuses(400, "Informe o motivo com até 500 caracteres.")
            val request = reversal("reason" to " Conta errada ")
            val reopened = post(route, request).body()
            assertEquals("open 100.00", state(reopened))
            val said = json.valueToTree<JsonNode>(mapOf("date" to "2026-01-22", "reason" to "Conta errada"))
            assertEquals(listOf(said), reopened["settlements"].values().map { it["reversal"] })
            assertEquals(reopened, get(title))
            assertEquals(reopened, post(route, request).body())
            post(route, request + ("reason" to "Outro")).refuses(409, STALE)
            post(route, reversal()).refuses(409, REVERSED)
            assertEquals(before.zip(listOf(1, 1, 2)) { held, more -> held + more }, counts())
            assertEquals(
                flows,
                statement()["items"].values().filter { it["description"] == reopened["title"]["description"] }
                    .map { it["flow"].stringValue() },
            )
            assertEquals("500.00", closing())
            val steps = listOf("titles.settle", "titles.settlement.reverse").map { "$it Liquidação ${last(settled)}" }
            assertEquals(steps, history(title).drop(1))
        }
        assertEquals(6, facts().size)
    }

    /** A conta inativada depois da liquidação recebe o dinheiro de volta, e a chave de um estorno não estorna outra liquidação. */
    @Test fun aReversalReachesAnInactiveAccountAndItsKeyServesOneSettlement() {
        val (first, second) = List(2) { last(settle(payable, "30", "date" to "2026-01-2$it")) }
        db.update("update financial_account set active=false where company_id=? and id=?", company, bank)
        val request = reversal()
        assertEquals("open 70.00", state(post("$payable/settlements/$first/reversal", request).body()))
        post("$payable/settlements/$second/reversal", request).refuses(409, STALE)
        assertEquals(listOf(2, 1, 3), counts())
    }

    @Test fun aRepeatedSettlementCountsOnce() {
        val request = settlement("60")
        val first = post("$payable/settlements", request).body()
        assertEquals(first, post("$payable/settlements", request).body())
        post("$payable/settlements", request + ("principal" to "30")).refuses(409, STALE)
        post("$receivable/settlements", request).refuses(409, STALE)
        assertEquals(listOf(1, 0, 1), counts())
        assertEquals(2 to 3, history(payable).size to facts().size)
    }

    /** Quem perdeu a resposta reenvia depois que outro liquidou o resto: recebe a ficha, e não uma recusa pelo saldo que sobrou. */
    @Test fun aLostAnswerIsRepeatedAfterTheBalanceIsGone() {
        val request = settlement("60")
        post("$payable/settlements", request).body()
        val settled = settle(payable, "40")
        assertEquals(settled, post("$payable/settlements", request).body())
        assertEquals(listOf(2, 0, 2), counts())
    }

    /** Pelas duas naturezas: com liquidação de pé, nem o valor muda nem o título se cancela. Estornada, os dois voltam a valer. */
    @Test fun aSettledTitleKeepsItsAmountAndIsNotCancelled() {
        for (title in listOf(payable, receivable)) {
            val settled = settle(title, "60")
            val read = settled["title"]
            val party = read["party"]["id"]?.stringValue()?.let(UUID::fromString)
            val same = details(party, UUID.fromString(read["account"]["id"].stringValue()), "Outra descrição") + ("revision" to 1)
            val cancellation = mapOf("reason" to "Erro", "revision" to 2)
            val put = { body: Map<String, Any?> -> call(HttpMethod.PUT, title, body) }
            put(same + ("amount" to "120.00")).refuses(409, "Estorne as liquidações antes de mudar o valor.")
            assertEquals("open 40.00", state(put(same).body()))
            post("$title/cancellation", cancellation).refuses(409, "Estorne as liquidações antes de cancelar.")
            assertEquals("open 40.00", state(get(title)))
            post("$title/settlements/${last(settled)}/reversal", reversal()).body()
            assertEquals("open 120.00", state(put(same + mapOf("amount" to "120.00", "revision" to 2)).body()))
            assertEquals("cancelled 120.00", state(post("$title/cancellation", cancellation + ("revision" to 3)).body()))
            post("$title/settlements", settlement("60")).refuses(409, GONE)
        }
    }

    /** A liquidação se acha pelo título dela: a de outro título, a da outra natureza e a de outra empresa não existem ali. */
    @Test fun aSettlementOfAnotherTitleDoesNotExist() {
        val (paid, received) = last(settle(payable, "60")) to last(settle(receivable, "60"))
        post("$payable/settlements/$received/reversal", reversal()).refuses(404, MISSING)
        post("$payable/settlements/${UUID.randomUUID()}/reversal", reversal()).refuses(404, MISSING)
        val crossed = receivable.replace("receivables", "payables")
        // O corpo não vale: o 404 vem antes de qualquer outra regra.
        post("$crossed/settlements/$received/reversal", reversal("reason" to "")).refuses(404, "Título não encontrado.")
        post("$crossed/settlements", settlement("0")).refuses(404, "Título não encontrado.")
        call(HttpMethod.POST, "$payable/settlements/$paid/reversal", reversal(), sibling).refuses(404, "Título não encontrado.")
        assertEquals(listOf(2, 0, 2), counts())
    }

    /** Quem lança não liquida, e quem liquida uma natureza não liquida a outra. */
    @Test fun settlingNeedsItsOwnPermission() {
        val (clerk, payer) = db.createAccount(company) to db.createAccount(company)
        db.join(company, clerk, *Permission.entries.filter { it.key in WRITE }.toTypedArray())
        db.join(company, payer, Permission.PAYABLES_OPEN, Permission.PAYABLES_SETTLE)
        val made = listOf(payable, receivable).associateWith { last(settle(it, "10")) }
        fun statuses(by: UUID, title: String) = listOf(
            "$title/settlements" to settlement("10"),
            "$title/settlements/${made[title]}/reversal" to reversal(),
        ).map { (route, body) -> call(HttpMethod.POST, route, body, by = by).andReturn().response.status }
        for (title in made.keys) assertEquals(listOf(403, 403), statuses(clerk, title), title)
        assertEquals(listOf(403, 403), statuses(payer, receivable))
        assertEquals(listOf(200, 200), statuses(payer, payable))
    }

    /**
     * O gatilho recusa a conta da API e a dona do esquema. Sem transação de teste, para a dona do esquema, que está em outra conexão, ver
     * as linhas gravadas aqui.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun theLedgersRefuseUpdateAndDelete() {
        post("$payable/settlements/${last(settle(payable, "60"))}/reversal", reversal()).body()
        val changes = listOf("title_settlement" to "settled_on", "title_settlement_reversal" to "reversed_on")
        for (connection in listOf(schemaOwner(), db)) {
            for ((table, day) in changes) {
                for (change in listOf("update $table set $day='2026-01-01' where company_id=?", "delete from $table where company_id=?")) {
                    val refused = assertThrows<DataAccessException>(change) { connection.update(change, company) }
                    assertEquals("45000", (refused.rootCause as? SQLException)?.sqlState, change)
                }
            }
        }
        assertEquals(listOf(1, 1, 2), counts())
    }

    /** O caixa e os títulos contam a mesma história, aqui e na demonstração. */
    @Test fun theBooksAgree() {
        settle(payable, "40", "interest" to "2", "fine" to "1")
        val undone = settle(payable, "60", "discount" to "5")
        post("$payable/settlements/${last(undone)}/reversal", reversal()).body()
        settle(payable, "25.55", "date" to "2026-01-21")
        val wrong = settle(receivable, "100", "fine" to "4")
        post("$receivable/settlements/${last(wrong)}/reversal", reversal()).body()
        settle(receivable, "70", "interest" to "0.10", "discount" to "0.03")
        for (books in listOf(company, Demo.COMPANY)) {
            assertTrue(db.one("select count(*) from title_settlement where company_id=?", Int::class.java, books) > 0, books)
            assertEquals(0 to 0, differences(books), books)
        }
        // −43,00 − 25,55 + 70,07.
        assertEquals("501.52", closing())
        // A conferência enxerga um centavo de cada lado: uma consulta que nunca acha nada também diria que os livros batem.
        val rogue =
            "insert into cash_movement(company_id,id,account_id,occurred_on,amount,description) values(?,?,?,'2026-01-20',0.01,'Sobra')"
        db.update(rogue, company, UUID.randomUUID(), bank)
        db.update("update title set balance=balance-0.01 where company_id=? and id=?", company, payable.substringAfter('/'))
        assertEquals(1 to 1, differences(company))
    }

    /** Quantos movimentos não batem com as liquidações e os estornos, e quantos títulos têm o saldo errado. */
    private fun differences(books: String) = db.queryForList(UNMATCHED_CASH, String::class.java, books, books, books).size to
        db.queryForList(WRONG_BALANCES, String::class.java, books).size

    private companion object {
        val WRITE = setOf("payables.open", "payables.write", "receivables.open", "receivables.write")

        /** O que as liquidações e os estornos dizem que passou pelo caixa, com o sinal, menos o que os movimentos dizem. */
        const val UNMATCHED_CASH =
            """select concat(id,' ',sum(amount)) from (
                select s.id,if(t.kind='receivable',1,-1)*(s.principal+s.interest+s.fine-s.discount) amount
                    from title_settlement s join title t on t.company_id=s.company_id and t.id=s.title_id where s.company_id=?
                union all select r.id,if(t.kind='receivable',-1,1)*(s.principal+s.interest+s.fine-s.discount)
                    from title_settlement_reversal r join title_settlement s on s.company_id=r.company_id and s.id=r.settlement_id
                    join title t on t.company_id=s.company_id and t.id=s.title_id where r.company_id=?
                union all select m.id,-m.amount from cash_movement m where m.company_id=? and m.transfer_id is null
            ) books group by id having sum(amount)<>0 or count(*)<>2"""

        /** Os títulos em que o valor menos o saldo não é o principal das liquidações de pé. */
        const val WRONG_BALANCES =
            """select concat(t.id,' ',t.amount-t.balance) from title t
                left join title_settlement s on s.company_id=t.company_id and s.title_id=t.id
                left join title_settlement_reversal r on r.company_id=s.company_id and r.settlement_id=s.id
                where t.company_id=? group by t.id,t.amount,t.balance
                having t.amount-t.balance<>coalesce(sum(if(r.id is null,s.principal,0)),0)"""
    }
}

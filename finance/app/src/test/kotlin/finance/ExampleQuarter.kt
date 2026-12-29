package finance

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.titles.api.TitleKind
import finance.titles.api.TitleKind.PAYABLE
import finance.titles.api.TitleKind.RECEIVABLE
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.util.UUID

/** Os fatos de uma empresa nova gravados direto nas tabelas, para conferir o que os relatórios somam. As datas são ISO. */
class Bookkeeping(private val db: JdbcTemplate, val company: CompanyId) {
    /** A empresa que já existe, como a da demonstração, fica com o que tinha. */
    init {
        if (db.one("select count(*) from company where id=?", Int::class.java, company.value) == 0) db.createCompany(company.value)
    }

    fun party(name: String) = PartyId(db.addParty(company.value, name, "customer", "supplier"))

    /** Uma conta do plano sem código, num grupo só dela. */
    fun chartAccount(kind: TitleKind, name: String) = ChartAccountId(db.addChartAccount(company.value, nature(kind), name))

    /** As contas de um grupo do plano, cada uma com o código e o nome juntos, como em `1.01 Vendas`. */
    fun chartGroup(kind: TitleKind, name: String, vararg accounts: String): List<ChartAccountId> {
        val group = db.addChartGroup(company.value, nature(kind), name)
        return accounts.map {
            ChartAccountId(db.addChartAccount(company.value, nature(kind), it.substringAfter(' '), it.substringBefore(' '), group))
        }
    }

    private fun nature(kind: TitleKind) = if (kind == RECEIVABLE) "revenue" else "expense"

    fun deactivate(account: ChartAccountId) {
        db.update("update chart_account set active=false where company_id=? and id=?", company.value, account.value)
    }

    fun financialAccount(name: String, opened: String, opening: String): UUID =
        db.openFinancialAccount(company.value, name, opening, opened = opened)

    /** Um título em aberto, com a [competence] como `2026-10`. */
    fun title(
        kind: TitleKind,
        party: PartyId?,
        account: ChartAccountId,
        competence: String,
        due: String,
        amount: String,
        id: UUID = UUID.randomUUID(),
    ): Issued {
        db.update(
            """insert into title(company_id,id,plan_id,installment,installments,kind,party_id,account_id,description,competence,due_date,
                amount,balance,revision) values(?,?,?,1,1,?,?,?,'Ensaio',?,?,?,?,1)""",
            company.value,
            id,
            id,
            kind.key,
            party?.value,
            account.value,
            "$competence-01",
            due,
            amount,
            amount,
        )
        return Issued(id, kind)
    }

    fun settle(title: Issued, on: String, account: UUID, principal: String, extras: Extras = Extras()): Paid {
        val cash = with(extras) { listOf(principal, interest, fine).sumOf(::BigDecimal) - BigDecimal(discount) }
        val paid = Paid(title, BigDecimal(principal), move(account, on, if (title.kind == RECEIVABLE) cash else -cash), account, cash)
        db.update(
            """insert into title_settlement(company_id,id,title_id,settled_on,principal,interest,fine,discount,account_id,method,request_id)
                values(?,?,?,?,?,?,?,?,?,'pix',?)""",
            company.value,
            paid.id,
            title.id,
            on,
            principal,
            extras.interest,
            extras.fine,
            extras.discount,
            account,
            paid.id,
        )
        changeBalance(title, -paid.principal)
        return paid
    }

    fun reverse(paid: Paid, on: String) {
        val id = move(paid.account, on, if (paid.title.kind == RECEIVABLE) -paid.cash else paid.cash, reverses = paid.id)
        db.update(
            "insert into title_settlement_reversal(company_id,id,settlement_id,reversed_on,reason,request_id) values(?,?,?,?,'Ensaio',?)",
            company.value,
            id,
            paid.id,
            on,
            id,
        )
        changeBalance(paid.title, paid.principal)
    }

    fun cancel(title: Issued) {
        db.update("update title set cancellation_reason='Ensaio' where company_id=? and id=?", company.value, title.id)
    }

    fun transfer(on: String, from: UUID, to: UUID, amount: String, reverses: UUID? = null): UUID {
        val id = UUID.randomUUID()
        db.update(
            """insert into treasury_transfer(company_id,id,from_account_id,to_account_id,occurred_on,amount,description,reverses_id,request_id)
                values(?,?,?,?,?,?,'Ensaio',?,?)""",
            company.value,
            id,
            from,
            to,
            on,
            amount,
            reverses,
            id,
        )
        move(from, on, -BigDecimal(amount), transfer = id)
        move(to, on, BigDecimal(amount), transfer = id)
        return id
    }

    private fun move(account: UUID, on: String, amount: BigDecimal, transfer: UUID? = null, reverses: UUID? = null): UUID {
        val id = UUID.randomUUID()
        db.update(
            """insert into cash_movement(company_id,id,account_id,occurred_on,amount,description,transfer_id,reverses_id)
                values(?,?,?,?,?,'Ensaio',?,?)""",
            company.value,
            id,
            account,
            on,
            amount,
            transfer,
            reverses,
        )
        return id
    }

    private fun changeBalance(title: Issued, by: BigDecimal) {
        db.update("update title set balance=balance+? where company_id=? and id=?", by, company.value, title.id)
    }

    data class Issued(val id: UUID, val kind: TitleKind)

    data class Extras(val interest: String = "0.00", val fine: String = "0.00", val discount: String = "0.00")

    /** Uma liquidação: o [id] é o do movimento, e [cash], o que passou pela conta, sem sinal. */
    data class Paid(val title: Issued, val principal: BigDecimal, val id: UUID, val account: UUID, val cash: BigDecimal)
}

/**
 * O trimestre conferido à mão de `docs/qa/fase-2-exemplo.md`, gravado numa empresa nova. Os títulos têm lá a letra e as liquidações, o
 * número que têm aqui. O que os testes esperam sai das seções dele, e não destas contas.
 */
class ExampleQuarter(db: JdbcTemplate, company: CompanyId) {
    private val books = Bookkeeping(db, company)
    val bank = books.financialAccount("Banco Exemplo", "2026-09-30", "10000.00")
    val safe = books.financialAccount("Caixa", "2026-09-30", "500.00")
    val newBank = books.financialAccount("Banco Novo", "2026-11-16", "2000.00")
    val rental = books.chartGroup(RECEIVABLE, "Outras receitas", "1.10 Locação de equipamentos").single()
    private val operating = books.chartGroup(RECEIVABLE, "Receita operacional", "1.01 Vendas", "1.02 Serviços")
    val sales = operating[0]
    val services = operating[1]
    private val fixed = books.chartGroup(PAYABLE, "Despesas fixas", "2.01 Aluguel", "2.02 Internet")
    val rent = fixed[0]
    val internet = fixed[1]
    private val variable = books.chartGroup(PAYABLE, "Despesas variáveis", "3.01 Fornecedores", "3.02 Fretes")
    val suppliers = variable[0]
    val freight = variable[1]
    val aurora = books.party("Cliente Aurora")
    val bromelia = books.party("Cliente Bromélia")
    val cedro = books.party("Cliente Cedro")

    init {
        issueAndSettle()
        books.deactivate(internet)
        val transfer = books.transfer("2026-11-12", bank, safe, "1000.00")
        books.transfer("2026-12-02", safe, bank, "1000.00", reverses = transfer)
    }

    private fun issueAndSettle() = with(books) {
        val landlord = party("Imobiliária Fictícia")
        val dalia = party("Fornecedor Dália")
        val carrier = party("Transportadora Embaúba")
        val a = title(RECEIVABLE, aurora, sales, "2026-09", "2026-10-15", "400.00")
        val b1 = title(RECEIVABLE, aurora, sales, "2026-10", "2026-10-20", "333.33")
        val b2 = title(RECEIVABLE, aurora, sales, "2026-10", "2026-11-20", "333.33")
        title(RECEIVABLE, aurora, sales, "2026-10", "2026-12-20", "333.34")
        val c = title(RECEIVABLE, bromelia, services, "2026-11", "2026-11-10", "900.00")
        val d = title(RECEIVABLE, cedro, sales, "2026-11", "2026-12-15", "1800.00")
        title(RECEIVABLE, cedro, rental, "2026-12", "2027-01-08", "600.00")
        val f = title(PAYABLE, landlord, rent, "2026-10", "2026-11-05", "1200.00")
        val g = title(PAYABLE, landlord, rent, "2026-11", "2026-12-05", "1200.00")
        title(PAYABLE, landlord, rent, "2026-12", "2027-01-05", "1200.00")
        val i = title(PAYABLE, null, internet, "2026-11", "2026-11-25", "150.00")
        val j1 = title(PAYABLE, dalia, suppliers, "2026-10", "2026-10-30", "450.00")
        title(PAYABLE, dalia, suppliers, "2026-10", "2026-11-30", "450.00")
        val k = title(PAYABLE, dalia, suppliers, "2026-11", "2026-11-18", "700.00")
        title(PAYABLE, carrier, freight, "2026-11", "2026-12-10", "95.50")
        title(PAYABLE, carrier, freight, "2026-12", "2026-12-22", "180.00")
        settle(a, "2026-10-15", bank, "400.00")
        settle(b1, "2026-10-20", bank, "333.33")
        settle(j1, "2026-10-30", bank, "450.00", Bookkeeping.Extras(discount = "30.00"))
        settle(f, "2026-11-05", bank, "1200.00")
        val fifth = settle(c, "2026-11-10", bank, "900.00", Bookkeeping.Extras(discount = "50.00"))
        val sixth = settle(k, "2026-11-18", bank, "700.00")
        settle(b2, "2026-11-20", safe, "200.00")
        settle(i, "2026-11-25", safe, "150.00")
        reverse(sixth, "2026-12-01")
        cancel(k)
        reverse(fifth, "2026-12-03")
        settle(b2, "2026-12-05", safe, "133.33", Bookkeeping.Extras(interest = "4.00", fine = "2.67"))
        settle(g, "2026-12-07", bank, "1200.00", Bookkeeping.Extras(interest = "12.00", fine = "24.00"))
        settle(d, "2026-12-15", newBank, "1300.00")
    }
}

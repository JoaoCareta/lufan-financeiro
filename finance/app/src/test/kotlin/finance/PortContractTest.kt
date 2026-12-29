package finance

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.access.api.AuditedOperation
import finance.access.api.Authorizer
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.access.api.Permission
import finance.access.api.RecordNames
import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.ChartAccounts
import finance.chart.api.Nature
import finance.parties.api.Parties
import finance.parties.api.PartyId
import finance.parties.api.PartyRole
import finance.parties.api.PartySummary
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Money
import finance.shared.web.TrustedIssuers
import finance.titles.api.AccruedAmount
import finance.titles.api.OutstandingAmount
import finance.titles.api.ReceivedAmount
import finance.titles.api.SettledAmount
import finance.titles.api.TitleKind.PAYABLE
import finance.titles.api.TitleKind.RECEIVABLE
import finance.titles.api.TitleReadings
import finance.treasury.api.AccountBalance
import finance.treasury.api.Cash
import finance.treasury.api.CashEntry
import finance.treasury.api.CashReadings
import finance.treasury.api.DailyCash
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import finance.treasury.api.FinancialAccounts
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
import finance.treasury.api.OpenedAccount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.reflect.full.primaryConstructor

/**
 * Contrato das portas que um contexto usa do outro, exercido contra o provedor real: o consumidor conta com estas respostas e
 * com estes erros, e mudar qualquer um deles exige mudar o consumidor. Cada caso usa uma empresa nova.
 */
@SpringBootTest
@Transactional
class PortContractTest @Autowired constructor(
    private val authorizer: Authorizer,
    private val audit: OperationAudit,
    private val locks: CompanyLock,
    private val companies: CompanyDirectory,
    private val issuers: TrustedIssuers,
    private val parties: Parties,
    private val charts: ChartAccounts,
    private val cash: Cash,
    private val accounts: FinancialAccounts,
    private val titles: TitleReadings,
    private val cashReadings: CashReadings,
    private val records: RecordNames,
    private val db: JdbcTemplate,
) {
    private val company = CompanyId("contrato-${UUID.randomUUID()}")

    /** Toda interface dos pacotes `api` com um bean que a atende entra no construtor deste teste, para ser exercida aqui. */
    @Test fun everyPublishedPortIsExercisedHere(@Autowired context: ApplicationContext) {
        val published = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")
            .filter { it.packageName.endsWith(".api") && it.isInterface && !it.isAnnotation }.map { it.reflect() }
            .filter { context.getBeanNamesForType(it).isNotEmpty() }.map { it.name }
        assertTrue(published.isNotEmpty())
        val exercised = checkNotNull(PortContractTest::class.primaryConstructor).parameters.map { it.type.toString() }
        assertEquals(emptyList<String>(), published - exercised.toSet(), "porta sem contrato conferido")
    }

    /** Quem não tem a ação é negado pela [Authorizer.scope] e recebe um escopo sem concessão da [Authorizer.availableScope]. */
    @Test fun theAuthorizerAnswersWithTheGrantOrRefuses() {
        db.createCompany(company.value)
        val granted = db.createAccount().also { db.join(company.value, it, Permission.PARTIES_OPEN) }
        val access = authorizer.require(Demo.actor(granted), Permission.PARTIES_OPEN, company)
        assertEquals(CompanyAccess(company, GroupId(Demo.GROUP), Demo.actor(granted)), access)
        assertTrue(authorizer.scope(Demo.actor(granted), Permission.PARTIES_OPEN, company).granted)
        val member = Demo.actor(db.createAccount().also { db.join(company.value, it) })
        assertFalse(authorizer.availableScope(member, Permission.PARTIES_OPEN, company).granted)
        assertThrows<DomainError.Forbidden> { authorizer.require(member, Permission.PARTIES_OPEN, company) }
        assertThrows<DomainError.Forbidden> { authorizer.scope(member, Permission.PARTIES_OPEN, company) }
        val outsider = Demo.actor(db.createAccount())
        assertThrows<DomainError.Forbidden> { authorizer.availableScope(outsider, Permission.PARTIES_OPEN, company) }
    }

    private fun record() = audit.record(Demo.actor(Demo.reader), AuditedOperation.PARTY_DEACTIVATE, company, UUID.randomUUID(), "Ensaio")

    /** A operação entra no histórico da empresa do alvo, junto com o comando. */
    @Test fun theOperationIsRecordedInTheCompanyOfTheTarget() {
        db.createCompany(company.value)
        record()
        assertEquals(
            "parties.deactivate allowed Ensaio",
            db.one("select concat(action,' ',result,' ',reason) from access_audit where company_id=?", String::class.java, company.value),
        )
    }

    /** Fora da transação do comando, a operação ficaria no histórico mesmo com o comando desfeito. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun recordingAnOperationOutsideATransactionIsRefused() {
        assertThrows<IllegalTransactionStateException> { record() }
    }

    /**
     * O histórico guarda só o id: cada contexto dá o nome dos registros dele, e a parcela diz qual é. O registro de outra empresa e o
     * que não existe ficam sem nome.
     */
    @Test fun everyContextNamesItsRecordsForTheHistory() {
        val own = mapOf(
            Demo.party to "Papelaria Modelo",
            Demo.chartGroup to "Receita operacional",
            Demo.chartAccount to "Vendas",
            Demo.financialAccount to "Banco Modelo",
            Demo.transfer to "Reforço do caixa",
            Demo.payable to "Material de escritório",
            Demo.receivable to "Venda parcelada (1 de 3)",
            Demo.payableSettlement to "de 20/11/2026",
        )
        assertEquals(own, records.names(CompanyId(Demo.COMPANY), own.keys + UUID.randomUUID()))
        assertEquals(emptyMap<UUID, String>(), records.names(CompanyId(Demo.OTHER_COMPANY), own.keys))
        assertEquals(emptyMap<UUID, String>(), records.names(CompanyId(Demo.COMPANY), emptySet()))
    }

    /** Até o fim do comando, nenhum outro trava a empresa. */
    @Test fun theLockedCompanyWaitsForTheCommand() {
        val elsewhere = schemaOwner()
        fun free() = elsewhere.queryForList("select id from company where id=? for update skip locked", String::class.java, Demo.COMPANY)
        assertEquals(listOf(Demo.COMPANY), free())
        locks.lock(CompanyId(Demo.COMPANY))
        assertEquals(emptyList<String>(), free())
    }

    /** Fora da transação do comando, a trava seria solta antes de ele gravar. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun lockingACompanyOutsideATransactionIsRefused() {
        assertThrows<IllegalTransactionStateException> { locks.lock(company) }
    }

    /** O dia é o do fuso da empresa: entre os dois extremos há sempre ao menos um dia de diferença. */
    @Test fun theDayOfACompanyFollowsItsTimeZone() {
        val late = CompanyId("$company-b")
        for ((id, zone) in mapOf(company to "Pacific/Kiritimati", late to "Pacific/Pago_Pago")) {
            db.createCompany(id.value)
            db.update("update company set time_zone=? where id=?", zone, id.value)
            assertEquals(ZoneId.of(zone), companies.timeZone(id))
        }
        assertTrue(companies.today(company) > companies.today(late))
    }

    /** Sem chaves, o token nem chega à conferência da assinatura. */
    @Test fun onlyTheIssuerOfAnActiveClientHasKeys() {
        assertNull(issuers.jwks("https://desconhecido.example/realms/x"))
        val issuer = "https://ensaio.example/realms/$company"
        db.createGroup(company.value)
        db.update("update tenant set issuer=?, jwks_uri='http://chaves.invalid/ensaio' where group_id=?", issuer, company.value)
        assertEquals("http://chaves.invalid/ensaio", issuers.jwks(issuer))
        db.update("update tenant set suspended_at=utc_timestamp(6) where group_id=?", company.value)
        assertNull(issuers.jwks(issuer))
    }

    /** O consumidor recebe só os parceiros da empresa que perguntou, inclusive os inativos: um registro antigo ainda os cita. */
    @Test fun theSummariesAreOfThePartiesOfTheCompany() {
        db.createCompany(company.value)
        fun party(name: String, company: CompanyId, active: Boolean, vararg roles: PartyRole): PartySummary {
            val id = UUID.randomUUID()
            db.update(
                "insert into party(company_id,id,name,active,revision,request_id) values(?,?,?,?,1,?)",
                company.value,
                id,
                name,
                active,
                UUID.randomUUID(),
            )
            for (role in roles) db.update("insert into party_role(company_id,party_id,role) values(?,?,?)", company.value, id, role.key)
            return PartySummary(PartyId(id), name, roles.toSet(), active)
        }
        val own = listOf(
            party("Papelaria", company, active = true, PartyRole.SUPPLIER, PartyRole.CUSTOMER),
            party("Ana", company, active = false, PartyRole.EMPLOYEE),
        )
        val foreign = party("Alheia", CompanyId(Demo.COMPANY), active = true, PartyRole.CUSTOMER)
        val asked = (own + foreign).map { it.id }.toSet() + PartyId(UUID.randomUUID())
        assertEquals(own.associateBy { it.id }, parties.summaries(company, asked))
        assertEquals(emptyMap<PartyId, PartySummary>(), parties.summaries(company, emptySet()))
    }

    /**
     * Só as contas da empresa que perguntou, com o nome e a natureza do grupo. A inativa, ou a de grupo inativo, vem marcada: o título
     * antigo ainda a cita, e o novo não a aceita.
     */
    @Test fun theChartAnswersWithTheAccountsOfTheCompany() {
        db.createCompany(company.value)
        fun group(name: String, nature: Nature, company: CompanyId, active: Boolean): UUID = UUID.randomUUID().also {
            db.update(
                "insert into chart_group(company_id,id,nature,name,active,revision,request_id) values(?,?,?,?,?,1,?)",
                company.value,
                it,
                nature.key,
                name,
                active,
                UUID.randomUUID(),
            )
        }
        fun account(name: String, code: String?, group: UUID, company: CompanyId, active: Boolean) =
            ChartAccountId(UUID.randomUUID()).also {
                db.update(
                    "insert into chart_account(company_id,id,group_id,code,name,active,revision,request_id) values(?,?,?,?,?,?,1,?)",
                    company.value,
                    it.value,
                    group,
                    code,
                    name,
                    active,
                    UUID.randomUUID(),
                )
            }
        val sales = group("Vendas", Nature.REVENUE, company, active = true)
        val closed = group("Encerrado", Nature.EXPENSE, company, active = false)
        val own = listOf(
            ChartAccountSummary(account("Balcão", "1.01", sales, company, true), "1.01", "Balcão", "Vendas", Nature.REVENUE, true),
            ChartAccountSummary(account("Feira", null, sales, company, false), null, "Feira", "Vendas", Nature.REVENUE, false),
            ChartAccountSummary(account("Multas", null, closed, company, true), null, "Multas", "Encerrado", Nature.EXPENSE, false),
        )
        val other = CompanyId(Demo.COMPANY)
        val foreign = account("Alheia", null, group("Alheio", Nature.EXPENSE, other, active = true), other, active = true)
        val asked = own.map { it.id }.toSet() + foreign + ChartAccountId(UUID.randomUUID())
        assertEquals(own.associateBy { it.id }, charts.summaries(company, asked))
        assertEquals(emptyMap<ChartAccountId, ChartAccountSummary>(), charts.summaries(company, emptySet()))
    }

    private fun entry(account: UUID, date: LocalDate = LocalDate.of(2026, 1, 20)) = CashEntry(
        MovementId(UUID.randomUUID()),
        FinancialAccountId(account),
        date,
        Flow.INFLOW,
        Money.of("50.00".toBigDecimal()),
        "Ensaio",
    )

    private fun movements(company: CompanyId = this.company) = db.queryForList(
        "select concat(amount,' ',occurred_on) from cash_movement where company_id=? order by entry_number",
        String::class.java,
        company.value,
    )

    /** O consumidor não abre transação para o caixa: ele grava na do comando, e some com ela. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun theCashJoinsTheTransactionOfTheCaller(@Autowired transactions: PlatformTransactionManager) {
        val entry = entry(Demo.financialAccount, LocalDate.of(2026, 11, 20))
        val demo = CompanyId(Demo.COMPANY)
        assertThrows<IllegalTransactionStateException> { cash.record(demo, entry) }
        assertThrows<IllegalTransactionStateException> {
            cash.reverse(demo, entry.movement, MovementId(UUID.randomUUID()), entry.date)
        }
        val before = movements(demo)
        TransactionTemplate(transactions).executeWithoutResult {
            cash.record(demo, entry)
            assertEquals(before + "50.00 2026-11-20", movements(demo))
            it.setRollbackOnly()
        }
        assertEquals(before, movements(demo))
    }

    /** A recusa é a do domínio, e o estorno volta até para a conta inativada depois do lançamento. */
    @Test fun theCashRefusesWhatTheAccountCannotTake() {
        db.createCompany(company.value)
        val account = db.openFinancialAccount(company.value, "Caixa")
        val closed = db.openFinancialAccount(company.value, "Antiga", active = false)
        val foreign = db.openFinancialAccount(Demo.COMPANY, "Alheia do ensaio")
        fun refusal(entry: CashEntry) = assertThrows<DomainError.Invalid> { cash.record(company, entry) }.message
        for (unknown in listOf(UUID.randomUUID(), foreign)) assertEquals("Escolha uma conta da empresa", refusal(entry(unknown)))
        assertEquals("A conta Antiga está inativa", refusal(entry(closed)))
        assertEquals("A data é anterior ao saldo inicial da conta Caixa", refusal(entry(account, LocalDate.of(2026, 1, 9))))
        val entry = entry(account)
        cash.record(company, entry)
        db.update("update financial_account set active=false where company_id=? and id=?", company.value, account)
        fun reverse() = cash.reverse(company, entry.movement, MovementId(UUID.randomUUID()), LocalDate.of(2026, 1, 21))
        reverse()
        assertEquals(listOf("50.00 2026-01-20", "-50.00 2026-01-21"), movements())
        assertEquals("Este movimento já foi estornado", assertThrows<DomainError.Conflict> { reverse() }.message)
        assertThrows<DomainError.NotFound> { cash.reverse(company, MovementId(UUID.randomUUID()), entry.movement, entry.date) }
        val side = assertThrows<DomainError.Conflict> {
            cash.reverse(CompanyId(Demo.COMPANY), Demo.transferMovement, MovementId(UUID.randomUUID()), LocalDate.of(2026, 11, 28))
        }
        assertEquals("Este movimento é de uma transferência: estorne a transferência inteira", side.message)
    }

    /** Só as contas da empresa que perguntou. A inativa vem marcada: o título antigo ainda a cita. */
    @Test fun theAccountsAnswerWithTheSummariesOfTheCompany() {
        db.createCompany(company.value)
        val own = listOf("Caixa" to true, "Antiga" to false).map { (name, active) ->
            FinancialAccountSummary(FinancialAccountId(db.openFinancialAccount(company.value, name, active = active)), name, active)
        }
        val asked = own.map { it.id }.toSet() + FinancialAccountId(Demo.financialAccount)
        assertEquals(own.associateBy { it.id }, accounts.summaries(company, asked))
        assertEquals(own.take(1).associateBy { it.id }, accounts.summaries(company, setOf(own.first().id)))
    }

    private fun money(text: String) = Money.of(text.toBigDecimal())

    private fun day(text: String) = LocalDate.parse(text)

    private val october = YearMonth.of(2026, 10)
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)

    /** O trimestre do exemplo na [company], com outro igual numa vizinha: a soma que juntasse as duas daria o dobro. */
    private fun quarter(): ExampleQuarter {
        ExampleQuarter(db, CompanyId("$company-v"))
        return ExampleQuarter(db, company)
    }

    /** Seção 3 do exemplo. O de setembro fica fora do período, e o cancelado, de todos. */
    @Test fun theTitlesAccrueInTheirMonth() = with(quarter()) {
        val expected = setOf(
            AccruedAmount(october, RECEIVABLE, sales, money("1000.00")),
            AccruedAmount(october, PAYABLE, rent, money("1200.00")),
            AccruedAmount(october, PAYABLE, suppliers, money("900.00")),
            AccruedAmount(november, RECEIVABLE, sales, money("1800.00")),
            AccruedAmount(november, RECEIVABLE, services, money("900.00")),
            AccruedAmount(november, PAYABLE, rent, money("1200.00")),
            AccruedAmount(november, PAYABLE, internet, money("150.00")),
            AccruedAmount(november, PAYABLE, freight, money("95.50")),
            AccruedAmount(december, RECEIVABLE, rental, money("600.00")),
            AccruedAmount(december, PAYABLE, rent, money("1200.00")),
            AccruedAmount(december, PAYABLE, freight, money("180.00")),
        )
        assertSame(expected, titles.accrued(company, october, december))
        assertSame(expected.filter { it.month == november }.toSet(), titles.accrued(company, november, november))
    }

    /** Seção 4. O estorno é negativo no mês dele, e o mês da liquidação não muda; o pagamento do título cancelado continua. */
    @Test fun theSettlementsAndTheReversalsCountInTheirOwnMonths() = with(quarter()) {
        val none = money("0.00")
        val expected = setOf(
            SettledAmount(october, RECEIVABLE, sales, money("733.33"), none, none, none),
            SettledAmount(october, PAYABLE, suppliers, money("450.00"), none, none, money("30.00")),
            SettledAmount(november, RECEIVABLE, sales, money("200.00"), none, none, none),
            SettledAmount(november, RECEIVABLE, services, money("900.00"), none, none, money("50.00")),
            SettledAmount(november, PAYABLE, rent, money("1200.00"), none, none, none),
            SettledAmount(november, PAYABLE, internet, money("150.00"), none, none, none),
            SettledAmount(november, PAYABLE, suppliers, money("700.00"), none, none, none),
            SettledAmount(december, RECEIVABLE, sales, money("1433.33"), money("4.00"), money("2.67"), none),
            SettledAmount(december, RECEIVABLE, services, money("-900.00"), none, none, money("-50.00")),
            SettledAmount(december, PAYABLE, rent, money("1200.00"), money("12.00"), money("24.00"), none),
            SettledAmount(december, PAYABLE, suppliers, money("-700.00"), none, none, none),
        )
        assertSame(expected, titles.settled(company, october, december))
        assertSame(expected.filter { it.month == november }.toSet(), titles.settled(company, november, november))
    }

    /** Seção 8. O estorno de novembro diminui dezembro, e o que se pagou a fornecedor não entra. */
    @Test fun theBiggestCustomersComeFirst() = with(quarter()) {
        val expected = listOf(
            ReceivedAmount(cedro, money("1300.00")),
            ReceivedAmount(aurora, money("140.00")),
            ReceivedAmount(bromelia, money("-850.00")),
        )
        assertEquals(expected, titles.received(company, december, 8))
        assertEquals(expected.take(2), titles.received(company, december, 2))
    }

    /** Os saldos da seção 1, no vencimento de cada um: os vencidos entram, e os de janeiro, só quando o período os alcança. */
    @Test fun theOpenBalancesAreDueUntilTheDay() = with(quarter()) {
        val expected = listOf(
            OutstandingAmount(day("2026-11-10"), RECEIVABLE, money("900.00")),
            OutstandingAmount(day("2026-11-30"), PAYABLE, money("450.00")),
            OutstandingAmount(day("2026-12-10"), PAYABLE, money("95.50")),
            OutstandingAmount(day("2026-12-15"), RECEIVABLE, money("500.00")),
            OutstandingAmount(day("2026-12-20"), RECEIVABLE, money("333.34")),
            OutstandingAmount(day("2026-12-22"), PAYABLE, money("180.00")),
        )
        assertEquals(expected, titles.outstanding(company, day("2026-12-31")))
        assertEquals(expected.take(4), titles.outstanding(company, day("2026-12-15")))
        val january = OutstandingAmount(day("2027-01-05"), PAYABLE, money("1200.00"))
        assertEquals(expected + january, titles.outstanding(company, day("2027-01-07")))
    }

    /** Seções 5 e 6. A transferência de 12/11 e o estorno dela, em 02/12, não aparecem; o dos títulos entra no sentido contrário. */
    @Test fun theCashOfADayLeavesTransfersOut() = with(quarter()) {
        fun entered(date: String, amount: String) = DailyCash(day(date), money(amount), Money.ZERO)
        fun left(date: String, amount: String) = DailyCash(day(date), Money.ZERO, money(amount))
        val expected = listOf(
            entered("2026-10-15", "400.00"),
            entered("2026-10-20", "333.33"),
            left("2026-10-30", "420.00"),
            left("2026-11-05", "1200.00"),
            entered("2026-11-10", "850.00"),
            left("2026-11-18", "700.00"),
            entered("2026-11-20", "200.00"),
            left("2026-11-25", "150.00"),
            entered("2026-12-01", "700.00"),
            left("2026-12-03", "850.00"),
            entered("2026-12-05", "140.00"),
            left("2026-12-07", "1236.00"),
            entered("2026-12-15", "1300.00"),
        )
        assertEquals(expected, cashReadings.daily(company, day("2026-10-01"), day("2026-12-31")))
        assertEquals(expected.subList(3, 8), cashReadings.daily(company, day("2026-11-05"), day("2026-11-25")))
    }

    /** Seção 8. A conta aberta depois do dia fica fora, e a inativa continua. */
    @Test fun theBalancesAreOfTheEndOfTheDay() = with(quarter()) {
        db.update("update financial_account set active=false where company_id=? and id=?", company.value, safe)
        fun balance(id: UUID, name: String, amount: String) =
            AccountBalance(FinancialAccountSummary(FinancialAccountId(id), name, active = id != safe), money(amount))
        fun balances(on: String) = cashReadings.balances(company, day(on))
        val eve = listOf(balance(bank, "Banco Exemplo", "8963.33"), balance(safe, "Caixa", "1500.00"))
        assertEquals(eve, balances("2026-11-15"))
        assertEquals(listOf(eve[0], balance(newBank, "Banco Novo", "2000.00"), eve[1]), balances("2026-11-16"))
        val today = listOf(
            balance(bank, "Banco Exemplo", "7877.33"),
            balance(newBank, "Banco Novo", "3300.00"),
            balance(safe, "Caixa", "690.00"),
        )
        assertEquals(today, balances("2026-12-15"))
        assertEquals(emptyList<AccountBalance>(), balances("2026-09-29"))
    }

    /** O saldo inicial é o da data dele: a conta de antes do período não é nova nele. */
    @Test fun theAccountsOpenedInThePeriodBringTheirOpening() = with(quarter()) {
        fun opened(from: String, until: String) = cashReadings.opened(company, day(from), day(until))
        val added = OpenedAccount(day("2026-11-16"), money("2000.00"))
        assertEquals(listOf(added), opened("2026-10-01", "2026-12-31"))
        assertEquals(listOf(added), opened("2026-11-16", "2026-11-16"))
        val first = listOf("10000.00", "500.00").map { OpenedAccount(day("2026-09-30"), money(it)) }
        assertSame((first + added).toSet(), opened("2026-09-30", "2026-11-16"))
    }

    /**
     * O que o exemplo não tem: dois títulos no mesmo vencimento, entrada e saída no mesmo dia e a liquidação no primeiro e no último dia
     * do mês.
     */
    @Test fun theFactsOfTheSameDayAddUp() = with(Bookkeeping(db, company)) {
        val bank = financialAccount("Banco", "2026-01-01", "0.00")
        val sales = chartAccount(RECEIVABLE, "Vendas")
        val customers = listOf("Ana", "Bia", "Caio").map(::party)
        val issued = customers.map { title(RECEIVABLE, it, sales, "2026-11", "2026-11-30", "100.00") }
        settle(issued[0], "2026-11-01", bank, "40.00")
        settle(issued[1], "2026-11-30", bank, "40.00")
        reverse(settle(issued[2], "2026-11-30", bank, "10.00"), "2026-11-30")
        val none = Money.ZERO
        assertEquals(
            listOf(SettledAmount(november, RECEIVABLE, sales, money("80.00"), none, none, none)),
            titles.settled(company, october, december),
        )
        assertEquals(titles.settled(company, october, december), titles.settled(company, november, november))
        assertEquals(
            listOf(OutstandingAmount(day("2026-11-30"), RECEIVABLE, money("220.00"))),
            titles.outstanding(company, day("2026-11-30")),
        )
        assertEquals(
            listOf(DailyCash(day("2026-11-01"), money("40.00"), none), DailyCash(day("2026-11-30"), money("50.00"), money("10.00"))),
            cashReadings.daily(company, day("2026-11-01"), day("2026-11-30")),
        )
        val received = listOf("40.00", "40.00", "0.00").zip(customers) { amount, customer -> ReceivedAmount(customer, money(amount)) }
        assertSame(received.toSet(), titles.received(company, november, 8))
    }

    /**
     * O empate segue o id, e não a ordem em que os clientes pagaram: aqui ela é a contrária. O corte no meio do empate leva sempre os
     * mesmos, e o cliente que o estorno deixou em zero continua na lista.
     */
    @Test fun equalCustomersFollowTheirIds() = with(Bookkeeping(db, company)) {
        val bank = financialAccount("Banco", "2026-01-01", "0.00")
        val sales = chartAccount(RECEIVABLE, "Vendas")
        repeat(TIED + 1) { party("Cliente $it") }
        val byId = db.query(
            "select id from party where company_id=? order by id",
            { row, _ -> PartyId(row.getObject(1, UUID::class.java)) },
            company.value,
        )
        fun pay(customer: PartyId) =
            settle(title(RECEIVABLE, customer, sales, "2026-11", "2026-11-30", "40.00"), "2026-11-10", bank, "40.00")
        byId.drop(1).reversed().forEach(::pay)
        reverse(pay(byId.first()), "2026-11-20")
        val expected = byId.drop(1).map { ReceivedAmount(it, money("40.00")) } + ReceivedAmount(byId.first(), Money.ZERO)
        assertEquals(expected, titles.received(company, november, TIED + 1))
        assertEquals(expected.take(3), titles.received(company, november, 3))
    }

    /** O estorno no mês da liquidação deixa a linha da conta, com zeros: o DRE mostra que ela teve lançamento. */
    @Test fun aReversalInTheSameMonthLeavesAZero() = with(Bookkeeping(db, company)) {
        val bank = financialAccount("Banco", "2026-01-01", "0.00")
        val sales = chartAccount(RECEIVABLE, "Vendas")
        val issued = title(RECEIVABLE, party("Ana"), sales, "2026-11", "2026-11-30", "100.00")
        reverse(settle(issued, "2026-11-10", bank, "100.00", Bookkeeping.Extras("3.00", "2.00", "1.00")), "2026-11-20")
        val none = Money.ZERO
        assertEquals(
            listOf(SettledAmount(november, RECEIVABLE, sales, none, none, none, none)),
            titles.settled(company, november, november),
        )
    }

    /** O dinheiro do título a receber cancelado depois do estorno entrou num mês e saiu no outro. */
    @Test fun theMoneyOfACancelledReceivableStaysInItsMonths() = with(Bookkeeping(db, company)) {
        val bank = financialAccount("Banco", "2026-01-01", "0.00")
        val customer = party("Ana")
        val issued = title(RECEIVABLE, customer, chartAccount(RECEIVABLE, "Vendas"), "2026-11", "2026-11-30", "100.00")
        reverse(settle(issued, "2026-11-10", bank, "100.00"), "2026-12-01")
        cancel(issued)
        assertEquals(listOf(ReceivedAmount(customer, money("100.00"))), titles.received(company, november, 8))
        assertEquals(listOf(ReceivedAmount(customer, money("-100.00"))), titles.received(company, december, 8))
    }

    /** A liquidação de uma empresa não encontra o título que tem o mesmo id na vizinha. */
    @Test fun theSameTitleIdInAnotherCompanyIsAnotherTitle() {
        val own = Bookkeeping(db, company)
        val neighbour = Bookkeeping(db, CompanyId("$company-v"))
        val sales = own.chartAccount(RECEIVABLE, "Vendas")
        val customer = own.party("Ana")
        val issued = own.title(RECEIVABLE, customer, sales, "2026-11", "2026-11-30", "100.00")
        val foreign = neighbour.chartAccount(RECEIVABLE, "Vendas")
        neighbour.title(RECEIVABLE, neighbour.party("Bia"), foreign, "2026-11", "2026-11-30", "100.00", issued.id)
        own.settle(issued, "2026-11-10", own.financialAccount("Banco", "2026-01-01", "0.00"), "40.00")
        val none = Money.ZERO
        assertEquals(
            listOf(SettledAmount(november, RECEIVABLE, sales, money("40.00"), none, none, none)),
            titles.settled(company, november, november),
        )
        assertEquals(listOf(ReceivedAmount(customer, money("40.00"))), titles.received(company, november, 8))
    }

    /** Cada leitura dos relatórios, com um período que alcança tudo o que o exemplo tem. */
    private fun readings(company: CompanyId): List<() -> List<Any>> {
        val (first, last) = day("2026-01-01") to day("2027-12-31")
        return listOf(
            { titles.accrued(company, YearMonth.from(first), YearMonth.from(last)) },
            { titles.settled(company, YearMonth.from(first), YearMonth.from(last)) },
            { titles.received(company, december, 8) },
            { titles.outstanding(company, last) },
            { cashReadings.balances(company, last) },
            { cashReadings.daily(company, first, last) },
            { cashReadings.opened(company, first, last) },
        )
    }

    /** A empresa sem nada tem listas vazias, mesmo com a vizinha cheia. */
    @Test fun aCompanyWithoutFactsHasNothingToReport() {
        ExampleQuarter(db, CompanyId("$company-v"))
        db.createCompany(company.value)
        assertEquals(emptyList<Any>(), readings(company).flatMap { it() })
        assertTrue(readings(CompanyId("$company-v")).all { it().isNotEmpty() })
    }

    /** Fora da transação da consulta, cada número seria de um instante. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun theReadingsJoinTheTransactionOfTheCaller() {
        for (read in readings(CompanyId(Demo.COMPANY))) assertThrows<IllegalTransactionStateException> { read() }
    }

    private fun assertSame(expected: Set<Any>, actual: List<Any>) {
        assertEquals(expected, actual.toSet())
        assertEquals(expected.size, actual.size, "linha repetida")
    }
}

/** Quantos clientes pagaram o mesmo. */
private const val TIED = 12

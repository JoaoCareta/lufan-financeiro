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
import finance.treasury.api.Cash
import finance.treasury.api.CashEntry
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.FinancialAccountSummary
import finance.treasury.api.FinancialAccounts
import finance.treasury.api.Flow
import finance.treasury.api.MovementId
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
}

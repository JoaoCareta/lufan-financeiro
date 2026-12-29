package finance

import finance.access.api.Permission
import finance.access.domain.PeopleSource
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

/** O que o próprio banco garante no acesso, mesmo que a aplicação erre. */
@SpringBootTest
@Transactional
class AccessSchemaTest @Autowired constructor(private val db: JdbcTemplate) {
    private val company = "esquema-${UUID.randomUUID()}"

    /** Dentro da transação do teste: criada no construtor, a empresa ficaria gravada. */
    @BeforeEach fun company() = db.createCompany(company)

    private fun createProfile(company: String) = UUID.randomUUID().also {
        db.update("insert into access_profile(id,company_id,name) values(?,?,'Consulta')", it, company)
    }

    @Test fun aPersonEntersACompanyOnceWithOneRuleForEachPermission() {
        val account = db.createAccount()
        db.join(company, account, Permission.PARTIES_OPEN)
        assertThrows<DuplicateKeyException> { db.join(company, account) }
        assertThrows<DuplicateKeyException> { db.allow(company, account, Permission.PARTIES_OPEN) }
    }

    @Test fun aPersonNeverEntersACompanyOfAnotherGroup() {
        fun enter(account: UUID, group: String) =
            db.update("insert into user_policy(company_id,account_id,group_id) values(?,?,?)", Demo.OTHER_COMPANY, account, group)
        val account = db.createAccount()
        for (group in listOf(Demo.GROUP, Demo.OTHER_GROUP)) {
            assertThrows<DataIntegrityViolationException>(group) { enter(account, group) }
        }
        assertEquals(1, enter(db.createAccount(Demo.OTHER_GROUP), Demo.OTHER_GROUP))
    }

    @Test fun aPersonNeverUsesAProfileOfAnotherCompany() {
        val account = db.createAccount()
        db.join(company, account)
        fun use(profile: UUID) = db.update("update user_policy set profile_id=? where account_id=?", profile, account)
        // Criado fora do assertThrows: o perfil existe, e o que o banco recusa é o uso dele.
        val foreign = createProfile(Demo.BRANCH)
        assertThrows<DataIntegrityViolationException> { use(foreign) }
        assertEquals(1, use(createProfile(company)))
    }

    @Test fun aRightOfTheProfileBelongsToTheCompanyOfTheProfile() {
        val profile = createProfile(company)
        db.update("insert into access_profile_right(profile_id,permission_key) values(?,'parties.open')", profile)
        assertEquals(company, db.one("select company_id from access_profile_right where profile_id=?", String::class.java, profile))
    }

    /** A conta ativa sem login não entraria, e a removida com login o prenderia para sempre. */
    @Test fun onlyTheRemovedAccountHasNoLogin() {
        val account = db.createAccount()
        assertThrows<DataIntegrityViolationException> { db.update("update account set directory_login=null where id=?", account) }
        assertThrows<DataIntegrityViolationException> { db.update("update account set removed_at=utc_timestamp(6) where id=?", account) }
        assertEquals(1, db.update("update account set removed_at=utc_timestamp(6),directory_login=null where id=?", account))
    }

    /** As colunas são binárias: com maiúsculas, a chave única deixaria passar o mesmo endereço e o mesmo login duas vezes. */
    @Test fun addressesAndLoginsAreStoredInLowercase() {
        val group = "minusculas-${UUID.randomUUID()}".also(db::createGroup)
        fun address(host: String) = db.update("update tenant set web_host=? where group_id=?", host, group)
        assertThrows<DataIntegrityViolationException> { address("$group.Example") }
        assertEquals(1, address("$group.example"))
        val account = db.createAccount()
        fun login(login: String) = db.update("update account set directory_login=? where id=?", login, account)
        assertThrows<DataIntegrityViolationException> { login("Maria-$account") }
        assertEquals(1, login("maria-$account"))
    }

    /** O cliente nasce com as pessoas cadastradas aqui, e o banco só guarda uma origem que o código sabe ler. */
    @Test fun aClientHasOneOfTheKnownSourcesOfPeople() {
        val group = "origem-${UUID.randomUUID()}".also(db::createGroup)
        fun source() = db.one("select people_source from tenant where group_id=?", String::class.java, group)
        assertEquals(PeopleSource.OWN.key, source())
        for (source in PeopleSource.entries) {
            db.update("update tenant set people_source=? where group_id=?", source.key, group)
            assertEquals(source.key, source())
        }
        for (unknown in listOf("erp", "", "Shared", null)) assertThrows<DataIntegrityViolationException>("$unknown") {
            db.update("update tenant set people_source=? where group_id=?", unknown, group)
        }
    }

    @Test fun oidcIdentityUsesExactStringComparison() {
        val issuer = "https://login.example/realms/" + UUID.randomUUID()
        db.update("update account set issuer=?, subject='João' where id=?", issuer, db.createAccount())

        fun accounts(issuer: String, subject: String) =
            db.one("select count(*) from account where issuer=? and subject=?", Int::class.java, issuer, subject)
        assertEquals(1, accounts(issuer, "João"))
        assertEquals(0, accounts(issuer.uppercase(), "João"))
        for (subject in listOf("joão", "Joao", "João ")) assertEquals(0, accounts(issuer, subject), subject)
    }

    @Test fun auditPreservesUtcMicrosecondsAfter2038() {
        val instant = LocalDateTime.of(2040, 6, 1, 12, 0, 0, 123456000)
        val correlation = UUID.randomUUID()
        db.update(
            """insert into access_audit(occurred_at,actor,issuer,action,target,result,reason,correlation)
            values (?,'ensaio','ensaio','ensaio','ensaio','allowed','ensaio',?)""",
            instant,
            correlation,
        )
        assertEquals(instant, db.one("select occurred_at from access_audit where correlation=?", LocalDateTime::class.java, correlation))
    }
}

package finance

import finance.access.application.AuditLog
import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AUDIT_DENIED
import finance.access.domain.AuditAction
import finance.shared.adapters.persistence.one
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** O histórico com contexto, as negativas somadas numa linha e as tabelas que só aceitam inclusão. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuditTrailTest @Autowired constructor(val audit: AuditLog, val db: JdbcTemplate, val mvc: MockMvc) {
    private val company = "historico-${UUID.randomUUID()}"

    private fun row(target: String) = db.queryForMap(
        "select actor,issuer,actor_name,group_id,company_id,result,occurrences from access_audit where target=?",
        target,
    )

    @Test fun eachEntryNamesWhoWhereAndInWhichGroup() {
        db.createCompany(company)
        val account = db.createAccount(name = "Ana")
        audit.record(Demo.actor(account), AuditAction.ACCOUNT_UPDATE, "$company/$account", AUDIT_ALLOWED, "Ensaio")
        assertEquals(
            listOf(account.toString(), Demo.issuer, "Ana", Demo.GROUP, company, AUDIT_ALLOWED, 1),
            row("$company/$account").values.toList(),
        )
        // Sem empresa no alvo (a negativa no login), o grupo vem da conta.
        val login = "login-$account"
        audit.record(Demo.actor(account), AuditAction.CONTEXT_READ, login, AUDIT_DENIED, "Ensaio")
        assertEquals(listOf(Demo.GROUP, null), listOf("group_id", "company_id").map { row(login)[it] })
    }

    /** A empresa não existe: a negativa fica no histórico do mesmo jeito, e insistir não enche a tabela. */
    @Test fun repeatedDenialsWithinAMinuteBecomeOneLineWithACounter() {
        repeat(20) {
            mvc.get("/api/companies/$company/administration") { with(Demo.token(Demo.reader)) }.andExpect { status { isForbidden() } }
        }
        val denial = row(company)
        assertEquals(listOf(AUDIT_DENIED, 20, null), listOf("result", "occurrences", "company_id").map { denial[it] })
    }

    @Test fun historyAndRemovedRecordsOnlyAcceptNewRows() {
        val account = db.createAccount()
        audit.record(Demo.actor(account), AuditAction.ACCOUNT_UPDATE, company, AUDIT_ALLOWED, "Ensaio")
        for (change in listOf(
            "delete from access_audit where target=?",
            "update access_audit set reason='outro' where target=?",
            // Uma linha aceita nunca vira contador.
            "update access_audit set occurrences=2,last_at=utc_timestamp(6) where target=?",
        )) {
            assertThrows<DataAccessException>(change) { db.update(change, company) }
        }
        assertEquals(1, db.one("select count(*) from access_audit where target=?", Int::class.java, company))
        val guarded = schemaOwner().queryForList(
            """select event_object_table from information_schema.triggers where trigger_schema=database()
            and trigger_name like '%append_only%' group by event_object_table having count(*)=2 order by 1""",
            String::class.java,
        )
        assertEquals(listOf("access_audit", "removed_record"), guarded)
    }

    @Test fun theApiAccountCannotChangeTheSchemaOrDropTheGuards() {
        assumeTrue(System.getenv("DB_MIGRATE_USER") != null, "A verificação separa a conta da API da conta das migrações")
        assertThrows<DataAccessException> { db.execute("drop trigger access_audit_append_only_delete") }
        assertThrows<DataAccessException> { db.execute("alter table access_audit drop column reason") }
    }
}

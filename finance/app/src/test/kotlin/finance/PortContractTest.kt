package finance

import finance.access.api.AuditedOperation
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.shared.adapters.persistence.one
import finance.shared.kernel.CompanyId
import finance.shared.web.TrustedIssuers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.ZoneId
import java.util.UUID

/**
 * Contrato das portas que um contexto usa do outro, exercido contra o provedor real: o consumidor conta com estas respostas e
 * com estes erros, e mudar qualquer um deles exige mudar o consumidor. Cada caso usa uma empresa nova.
 */
@SpringBootTest
@Transactional
class PortContractTest @Autowired constructor(
    private val audit: OperationAudit,
    private val locks: CompanyLock,
    private val companies: CompanyDirectory,
    private val issuers: TrustedIssuers,
    private val db: JdbcTemplate,
) {
    private val company = CompanyId("contrato-${UUID.randomUUID()}")

    private fun record(target: String) = audit.record(Demo.actor(Demo.reader), AuditedOperation.PARTY_DEACTIVATE, target, "Ensaio")

    /** A operação entra no histórico da empresa do alvo, junto com o comando. */
    @Test fun theOperationIsRecordedInTheCompanyOfTheTarget() {
        db.createCompany(company.value)
        record("$company/registro")
        assertEquals(
            "parties.deactivate allowed Ensaio",
            db.one("select concat(action,' ',result,' ',reason) from access_audit where company_id=?", String::class.java, company.value),
        )
    }

    /** Fora da transação do comando, a operação ficaria no histórico mesmo com o comando desfeito. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun recordingAnOperationOutsideATransactionIsRefused() {
        assertThrows<IllegalTransactionStateException> { record("$company/registro") }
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
}

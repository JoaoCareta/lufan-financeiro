package finance.access.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyDirectory
import finance.access.api.CompanyLock
import finance.access.api.OperationAudit
import finance.access.domain.AUDIT_ALLOWED
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** A auditoria dos outros contextos, sempre dentro da transação do comando deles. */
@Service
class OperationAuditLog(private val audit: AuditLog) : OperationAudit {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun record(actor: Actor, operation: AuditedOperation, company: CompanyId, id: UUID, detail: String) =
        audit.record(actor, operation, "$company/$id", AUDIT_ALLOWED, detail)
}

/** A trava da empresa para os outros contextos, sempre dentro da transação do comando deles. */
@Service
class CompanyLocks(private val companies: CompanyRepository) : CompanyLock {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun lock(company: CompanyId) = companies.lock(company)
}

@Service
class CompanyCalendar(private val companies: CompanyRepository, private val clock: Clock) : CompanyDirectory {
    override fun timeZone(company: CompanyId): ZoneId = companies.timeZone(company)

    override fun today(company: CompanyId): LocalDate = LocalDate.now(clock.withZone(timeZone(company)))
}

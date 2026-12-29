package finance.titles.application

import finance.access.api.AuditedOperation
import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.access.api.OperationAudit
import finance.shared.kernel.CompanyId
import finance.titles.api.TitlesChanged
import finance.titles.domain.Title
import finance.treasury.api.FinancialAccounts
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/** A ficha de um título, com o que ainda se lê dele: as parcelas do mesmo lançamento e as liquidações. */
@Component
class TitleRecords(
    private val titles: TitleRepository,
    private val settlements: SettlementRepository,
    private val names: TitleNames,
    private val accounts: FinancialAccounts,
    private val calendar: CompanyDirectory,
) {
    fun of(company: CompanyId, title: Title): TitleRecordView {
        val today = calendar.today(company)
        val made = settlements.of(company, title.id)
        val paidFrom = accounts.summaries(company, made.map { it.draft.account }.toSet())
        return TitleRecordView(
            names.views(company, listOf(title)).single(),
            titles.issuedBy(company, title.plan).map { InstallmentView.of(it, today) },
            made.map { SettlementView.of(it, paidFrom.getValue(it.draft.account)) },
        )
    }
}

/** O fim de todo comando de título, depois da última gravação: o histórico, o fato e a ficha. */
@Component
class TitleGate(private val audit: OperationAudit, private val events: ApplicationEventPublisher, private val records: TitleRecords) {
    fun done(access: CompanyAccess, operation: AuditedOperation, title: Title, detail: String): TitleRecordView {
        audit.record(access.actor, operation, access.company, title.id.value, detail)
        events.publishEvent(TitlesChanged(access.company))
        return records.of(access.company, title)
    }
}

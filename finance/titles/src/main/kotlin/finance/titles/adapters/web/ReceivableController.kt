package finance.titles.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.application.SettlementCommands
import finance.titles.application.TitleCommands
import finance.titles.application.TitlePageView
import finance.titles.application.TitleQuery
import finance.titles.application.TitleRecordView
import finance.treasury.api.MovementId
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** As contas a receber da empresa: os títulos com esta natureza. O da outra não existe nestas rotas. */
@RestController
@RequestMapping("/api/companies/{company}/receivables")
@CompanyRoutes(CompanyModule.RECEIVABLES)
class ReceivableController(
    private val query: TitleQuery,
    private val commands: TitleCommands,
    private val settlements: SettlementCommands,
) {
    @RequiresAction(Permission.RECEIVABLES_OPEN)
    @GetMapping
    fun page(access: CompanyAccess, @ModelAttribute search: TitleSearch): TitlePageView =
        query.page(access, KIND, search::filterOn, search.after)

    @RequiresAction(Permission.RECEIVABLES_OPEN)
    @GetMapping("/{id}")
    fun title(access: CompanyAccess, @PathVariable id: UUID): TitleRecordView = query.title(access, KIND, TitleId(id))

    @RequiresAction(Permission.RECEIVABLES_WRITE)
    @PostMapping
    fun issue(access: CompanyAccess, @RequestBody body: NewTitle): TitleRecordView =
        commands.issue(access, KIND, body.requestId, body.total(), body.installments)

    @RequiresAction(Permission.RECEIVABLES_WRITE)
    @PutMapping("/{id}")
    fun edit(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: EditedTitle): TitleRecordView =
        commands.edit(access, KIND, TitleId(id), body.edit())

    @RequiresAction(Permission.RECEIVABLES_WRITE)
    @PostMapping("/{id}/cancellation")
    fun cancel(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: TitleCancellation): TitleRecordView =
        commands.cancel(access, KIND, TitleId(id), body.reason, body.revision)

    @RequiresAction(Permission.RECEIVABLES_SETTLE)
    @PostMapping("/{id}/settlements")
    fun settle(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: NewSettlement): TitleRecordView =
        settlements.settle(access, KIND, TitleId(id), body.requestId, body::draftOn)

    @RequiresAction(Permission.RECEIVABLES_SETTLE)
    @PostMapping("/{id}/settlements/{settlement}/reversal")
    fun reverse(
        access: CompanyAccess,
        @PathVariable id: UUID,
        @PathVariable settlement: UUID,
        @RequestBody body: ReversedSettlement,
    ): TitleRecordView = settlements.reverse(access, KIND, TitleId(id), MovementId(settlement), body.requestId, body.date, body.reason)

    private companion object {
        val KIND = TitleKind.RECEIVABLE
    }
}

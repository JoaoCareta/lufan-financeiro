package finance.treasury.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.shared.kernel.CompanyId
import finance.shared.web.currentActor
import finance.treasury.api.FinancialAccountId
import finance.treasury.application.AccountCommands
import finance.treasury.application.AccountsView
import finance.treasury.application.FinancialAccountView
import finance.treasury.application.StatementSearch
import finance.treasury.application.StatementView
import finance.treasury.application.TransferCommands
import finance.treasury.application.TransferView
import finance.treasury.application.TreasuryQuery
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.format.annotation.DateTimeFormat.ISO
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID

/** As contas financeiras, o extrato e as transferências. Nada é excluído: a conta fica inativa, e o lançamento se estorna. */
@RestController
@RequestMapping("/api/companies/{company}/treasury")
@CompanyRoutes(CompanyModule.TREASURY)
class TreasuryController(
    private val query: TreasuryQuery,
    private val accounts: AccountCommands,
    private val transfers: TransferCommands,
) {
    @ScopedProjection
    @GetMapping("/accounts")
    fun accounts(@PathVariable company: String): AccountsView = query.accounts(currentActor(), CompanyId(company))

    @RequiresAction(Permission.TREASURY_WRITE)
    @PostMapping("/accounts")
    fun register(access: CompanyAccess, @RequestBody body: NewFinancialAccount): FinancialAccountView =
        accounts.register(access, body.requestId, body.details(), body::openingOn)

    @RequiresAction(Permission.TREASURY_WRITE)
    @PutMapping("/accounts/{id}")
    fun edit(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: EditedFinancialAccount): FinancialAccountView =
        accounts.edit(access, FinancialAccountId(id), body::editOn)

    /** A data vai em ISO, seja qual for o idioma do pedido. */
    @RequiresAction(Permission.TREASURY_BALANCES)
    @GetMapping("/accounts/{id}/statement")
    fun statement(
        access: CompanyAccess,
        @PathVariable id: UUID,
        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) until: LocalDate?,
        @RequestParam(required = false) after: String?,
    ): StatementView = query.statement(access, FinancialAccountId(id), StatementSearch(from, until, after))

    @RequiresAction(Permission.TREASURY_TRANSFER)
    @PostMapping("/transfers")
    fun transfer(access: CompanyAccess, @RequestBody body: NewTransfer): TransferView =
        transfers.transfer(access, body.requestId, body.draft())

    @RequiresAction(Permission.TREASURY_TRANSFER)
    @PostMapping("/transfers/{id}/reversal")
    fun reverse(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: TransferReversal): TransferView =
        transfers.reverse(access, id, body.requestId, body.date)
}

package finance.parties.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.parties.api.PartyId
import finance.parties.application.PartyCommands
import finance.parties.application.PartyQuery
import finance.parties.application.PartySearch
import finance.parties.application.PartyView
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.shared.web.currentActor
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** Os parceiros da empresa. Nenhum é excluído: o que deixa de ser usado fica inativo. */
@RestController
@RequestMapping("/api/companies/{company}/parties")
@CompanyRoutes(CompanyModule.PARTIES)
class PartyController(private val query: PartyQuery, private val commands: PartyCommands) {
    @ScopedProjection
    @GetMapping
    fun page(
        @PathVariable company: String,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false) role: String?,
        @RequestParam(required = false) active: Boolean?,
        @RequestParam(required = false) after: String?,
    ): Page<PartyView> = query.page(currentActor(), CompanyId(company), PartySearch(search, role, active, after))

    @ScopedProjection
    @GetMapping("/{id}")
    fun party(@PathVariable company: String, @PathVariable id: UUID): PartyView =
        query.party(currentActor(), CompanyId(company), PartyId(id))

    @RequiresAction(Permission.PARTIES_WRITE)
    @PostMapping
    fun register(access: CompanyAccess, @RequestBody body: NewParty): PartyView = commands.register(access, body.requestId, body.details())

    @RequiresAction(Permission.PARTIES_WRITE)
    @PutMapping("/{id}")
    fun edit(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: EditedParty): PartyView =
        commands.edit(access, PartyId(id), body.edit())
}

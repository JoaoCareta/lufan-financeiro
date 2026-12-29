package finance.access.application

import finance.access.api.RecordNames
import finance.access.domain.AdminPerson
import finance.access.domain.AuditPage
import finance.access.domain.DirectoryView
import finance.access.domain.PermissionCatalog
import finance.access.domain.PersonEntry
import finance.access.domain.citedIds
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.shared.kernel.Search
import finance.shared.kernel.Shown
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** A tela de administração, só para o administrador: o catálogo e os perfis numa leitura; as pessoas e o histórico, em páginas. */
@Service
class AdministrationQuery(
    private val gate: AdministrationGate,
    private val accounts: AccountRepository,
    private val profiles: ProfileRepository,
    private val authorization: AuthorizationService,
    private val audit: AuditLog,
    private val records: RecordNames,
    private val tenants: TenantRepository,
) {
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun view(actor: Actor, company: CompanyId): DirectoryView {
        val group = authorization.requireAdmin(actor, company)
        return DirectoryView(PermissionCatalog.modules, profiles.profiles(company), tenants.peopleSource(group))
    }

    @Transactional(readOnly = true)
    fun people(actor: Actor, company: CompanyId, search: String?, cursor: String?): Page<PersonEntry> {
        authorization.requireAdmin(actor, company)
        return accounts.page(company, Search.of(search), cursor)
    }

    /** O cadastro da pessoa com o resumo do que ela alcança. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun person(actor: Actor, company: CompanyId, id: UUID): AdminPerson {
        authorization.requireAdmin(actor, company)
        return gate.person(company, id)
    }

    @Transactional(readOnly = true)
    fun history(actor: Actor, company: CompanyId, before: Long?): AuditPage {
        val group = authorization.requireAdmin(actor, company)
        val page = AuditPage.of(audit.history(group, company, before, AuditPage.ENTRIES + 1))
        val cited = citedIds(page.entries)
        val plain = audit.removedProfiles(company, cited) + records.names(company, cited)
        return page.copy(names = plain.mapValues { Shown.Plain(it.value) } + accounts.names(group, cited))
    }
}

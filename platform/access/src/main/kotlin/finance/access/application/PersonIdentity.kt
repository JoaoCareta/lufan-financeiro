package finance.access.application

import finance.access.domain.AdminPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PeopleSource
import finance.access.domain.PersonInput
import finance.access.domain.linkedTo
import finance.access.domain.requireAnotherAdministrator
import finance.access.domain.requireFreeLogin
import finance.access.domain.requireSignedUp
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * A conta da pessoa e o login dela no diretório de identidades, os mesmos em todas as empresas do grupo: mudá-los, ou remover
 * a conta, exige administrar todas elas. O diretório muda por último ([send], [disable]): uma recusa dele desfaz a transação.
 *
 * Quem mantém a pessoa decide o que se faz com o login dela, e só aqui ([PeopleSource]). Cadastrada no Financeiro, o login é criado,
 * mudado e desativado junto com a conta. Cadastrada no ERP, o login é dele: daqui só se procura, e toda gravação para em [writable].
 */
@Component
class PersonIdentity(
    private val accounts: AccountRepository,
    private val policies: PersonPolicyRepository,
    private val authorities: AuthorityRepository,
    private val authorization: AuthorizationService,
    private val tenants: TenantRepository,
    private val directory: DirectoryIdentity,
) {
    fun source(group: GroupId): PeopleSource = tenants.peopleSource(group)

    /** O diretório vem antes, porque a conta nasce ligada ao assunto que ele devolve. */
    fun create(actor: Actor, group: GroupId, id: UUID, source: PeopleSource, input: PersonInput) {
        requireFreeLogin(accounts.loginTaken(actor.issuer, input.trimmedLogin, id))
        if (source == PeopleSource.SHARED) return link(actor, group, id, input)
        // Repetir a criação retoma o mesmo login.
        val subject = writable(source).provision(actor.issuer, id, input)
        accounts.create(id, group, Actor(actor.issuer, subject), input)
    }

    /**
     * Liga a conta nova ao login que a pessoa já tem no ERP. Ela pode já estar aqui, com o login que tinha antes. E, se já saiu
     * daqui, o login continuou o mesmo: a conta removida deixa o assunto dele para a nova.
     */
    private fun link(actor: Actor, group: GroupId, id: UUID, input: PersonInput) {
        val person = requireSignedUp(directory.find(actor.issuer, input.trimmedLogin))
        val linked = input.linkedTo(person)
        val identity = Actor(actor.issuer, person.subject)
        requireFreeLogin(authorities.account(identity) != null)
        accounts.releaseSubject(identity)
        accounts.create(id, group, identity, linked)
    }

    /**
     * Grava na conta o nome, o login e o e-mail novos, que valem em todas as empresas da pessoa, e devolve as outras além da
     * [company] que a mudança alcança; nenhuma, quando a conta não mudou.
     */
    fun save(actor: Actor, company: CompanyId, source: PeopleSource, prior: AdminPerson, change: IdentityChange): List<CompanyId> {
        if (change.none) return emptyList()
        source.requireOwnLogins()
        val id = prior.id
        val companies = administered(actor, id)
        change.requireOwner({ owns(actor, id) }) { policies.administratorAnywhere(id) }
        requireFreeLogin(accounts.loginTaken(accounts.identity(id).issuer, change.login, id))
        accounts.rename(id, change)
        policies.advanceOthers(company, id)
        return companies - company
    }

    fun send(source: PeopleSource, id: UUID, change: IdentityChange) {
        if (!change.none) writable(source).update(accounts.identity(id), change)
    }

    /** Se a conta de quem chama é a da própria pessoa. */
    fun owns(actor: Actor, id: UUID) = authorities.account(actor)?.id == id

    /** Devolve as empresas de que a pessoa saiu. */
    fun remove(actor: Actor, id: UUID): List<CompanyId> {
        val companies = administered(actor, id)
        requireAnotherAdministrator(id, policies.administrators(companies))
        accounts.remove(id)
        return companies
    }

    /** A pessoa do ERP sai só daqui: o login dela continua valendo lá. */
    fun disable(source: PeopleSource, id: UUID) {
        if (source == PeopleSource.OWN) writable(source).disable(accounts.identity(id))
    }

    /** O diretório para gravar, só com os logins daqui: nenhuma gravação o usa por outro caminho. */
    private fun writable(source: PeopleSource): DirectoryIdentity {
        source.requireOwnLogins()
        return directory
    }

    /** As empresas da pessoa, quando quem chama administra todas; senão, a negativa. */
    private fun administered(actor: Actor, id: UUID) = policies.companiesOf(id).also { authorization.requireAdmin(actor, it) }
}

package finance.access.application

import finance.access.domain.AdminPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.requireAnotherAdministrator
import finance.access.domain.requireFreeLogin
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * A conta da pessoa e o login dela no diretório de identidades, os mesmos em todas as empresas do grupo: mudá-los, ou remover
 * a conta, exige administrar todas elas. O diretório muda por último ([send], [disable]): uma recusa dele desfaz a transação.
 */
@Component
class PersonIdentity(
    private val accounts: AccountRepository,
    private val policies: PersonPolicyRepository,
    private val authorities: AuthorityRepository,
    private val authorization: AuthorizationService,
    private val directory: DirectoryIdentity,
) {
    /** O diretório vem antes, porque a conta nasce ligada ao assunto que ele devolve; repetir a criação retoma o mesmo login. */
    fun create(actor: Actor, group: GroupId, id: UUID, input: PersonInput) {
        requireFreeLogin(accounts.loginTaken(actor.issuer, input.trimmedLogin, id))
        val subject = directory.provision(actor.issuer, id, input)
        accounts.create(id, group, Actor(actor.issuer, subject), input)
    }

    /**
     * Grava na conta o nome, o login e o e-mail novos, que valem em todas as empresas da pessoa, e devolve as outras além da
     * [company] que a mudança alcança; nenhuma, quando a conta não mudou.
     */
    fun save(actor: Actor, company: CompanyId, prior: AdminPerson, change: IdentityChange): List<CompanyId> {
        if (change.none) return emptyList()
        val id = prior.id
        val companies = administered(actor, id)
        change.requireOwner({ owns(actor, id) }) { policies.administratorAnywhere(id) }
        requireFreeLogin(accounts.loginTaken(accounts.identity(id).issuer, change.login, id))
        accounts.rename(id, change)
        policies.advanceOthers(company, id)
        return companies - company
    }

    fun send(id: UUID, change: IdentityChange) {
        if (!change.none) directory.update(accounts.identity(id), change)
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

    fun disable(id: UUID) = directory.disable(accounts.identity(id))

    /** As empresas da pessoa, quando quem chama administra todas; senão, a negativa. */
    private fun administered(actor: Actor, id: UUID) = policies.companiesOf(id).also { authorization.requireAdmin(actor, it) }
}

package finance.access.application

import finance.access.domain.AccessChange
import finance.access.domain.AdminPerson
import finance.access.domain.AuditAction
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.grants
import finance.access.domain.personHistory
import finance.access.domain.personId
import finance.access.domain.replayedCreation
import finance.access.domain.requireRevision
import finance.access.domain.requireRoleKept
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Administração das pessoas da empresa. Cada cadastro tem uma revisão, e editar com a revisão antiga é conflito. A conta e o
 * login, os mesmos em todas as empresas do grupo, ficam com [PersonIdentity].
 */
@Service
class PersonAdministrationService(
    private val gate: AdministrationGate,
    private val identity: PersonIdentity,
    private val accounts: AccountRepository,
    private val policies: PersonPolicyRepository,
    private val profiles: ProfileRepository,
) {
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createPerson(actor: Actor, company: CompanyId, input: PersonInput): AdminPerson {
        val group = gate.lockedGroup(actor, company)
        input.validate()
        input.requireCredentials()
        val id = personId(group, input.id ?: UUID.randomUUID())
        replayedCreation(gate.find(company, id), accounts.exists(id)) { it.replays(input) }?.let { return it }
        input.validateRequirements(rights(company, input.profileId))
        identity.create(actor, group, id, input)
        policies.create(company, id, input)
        gate.done(actor, company, id, personHistory(null, input))
        return gate.person(company, id)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updatePerson(actor: Actor, company: CompanyId, id: UUID, input: PersonInput): AdminPerson {
        gate.lockedGroup(actor, company)
        input.validate()
        val prior = gate.person(company, id)
        requireRevision(prior.revision, input.revision)
        prior.requireRoleKept(input, { identity.owns(actor, id) }) { policies.administrators(listOf(company)) }
        input.validateRequirements(rights(company, input.profileId), grants(prior.rules, rights(company, prior.profileId)))
        val change = IdentityChange(prior, input)
        identity.save(actor, company, prior, change)
        policies.update(company, id, input)
        gate.done(actor, company, id, personHistory(prior, input))
        return gate.person(company, id).also { identity.send(id, change) }
    }

    /** Remove a conta de todas as empresas do grupo e desativa o login. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun deletePerson(actor: Actor, company: CompanyId, id: UUID, revision: Int) {
        gate.lockedGroup(actor, company)
        requireRevision(gate.person(company, id).revision, revision)
        identity.remove(actor, id)
        gate.done(actor, company, id, listOf(AccessChange(AuditAction.ACCOUNT_REMOVE)))
        identity.disable(id)
    }

    /** Os direitos do perfil escolhido; sem perfil, nenhum. */
    private fun rights(company: CompanyId, profile: UUID?): Set<String> {
        if (profile == null) return emptySet()
        return (profiles.profile(company, profile) ?: notFound(PROFILE_MISSING)).rights
    }
}

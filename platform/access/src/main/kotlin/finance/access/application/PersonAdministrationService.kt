package finance.access.application

import finance.access.domain.AccessChange
import finance.access.domain.AdminPerson
import finance.access.domain.AuditAction
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.access.domain.grants
import finance.access.domain.identityHistory
import finance.access.domain.personHistory
import finance.access.domain.personId
import finance.access.domain.requireRoleKept
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.notFound
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import finance.shared.kernel.requireRevision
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
    /** Uma pessoa nova. O mesmo pedido ([request]) com os mesmos dados devolve a que ele já criou. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createPerson(actor: Actor, company: CompanyId, request: UUID?, input: PersonInput): AdminPerson {
        val group = gate.lockedGroup(actor, company)
        val source = identity.source(group)
        source.validateNew(input)
        val id = personId(group, request ?: UUID.randomUUID())
        replayedCreation(gate.find(company, id), accounts.exists(id)) { source.replays(it, input) }?.let { return it }
        input.validateRequirements(rights(company, input.profileId))
        identity.create(actor, group, id, source, input)
        policies.create(company, id, input)
        gate.done(actor, id, mapOf(company to personHistory(null, input)))
        return gate.person(company, id)
    }

    /** A mesma edição, reenviada por quem não recebeu a resposta, devolve a pessoa como ela a deixou. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updatePerson(actor: Actor, company: CompanyId, id: UUID, revision: Int, input: PersonInput): AdminPerson {
        val source = identity.source(gate.lockedGroup(actor, company))
        input.validate()
        val prior = gate.person(company, id)
        replayedEdit(prior, prior.revision, revision) { it.replaysEdit(input) }?.let { return it }
        requireRevision(prior.revision, revision)
        prior.requireRoleKept(input, { identity.owns(actor, id) }) { policies.administrators(listOf(company)) }
        input.validateRequirements(rights(company, input.profileId), grants(prior.rules, rights(company, prior.profileId)))
        val change = IdentityChange(prior, input)
        val others = identity.save(actor, company, source, prior, change)
        policies.update(company, id, input)
        gate.done(actor, id, mapOf(company to personHistory(prior, input)) + others.associateWith { identityHistory(prior, input) })
        return gate.person(company, id).also { identity.send(source, id, change) }
    }

    /**
     * Remove a conta de todas as empresas do grupo e desativa o login que se cadastra aqui. Repetir a exclusão responde como a
     * primeira vez a quem a fez.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun deletePerson(actor: Actor, company: CompanyId, id: UUID, revision: Int) {
        val group = gate.lockedGroup(actor, company)
        val prior = gate.find(company, id) ?: return gate.requireRemoved(actor, AuditAction.ACCOUNT_REMOVE, company, id) { PERSON_MISSING }
        requireRevision(prior.revision, revision)
        val left = identity.remove(actor, id)
        gate.done(actor, id, left.associateWith { listOf(AccessChange(AuditAction.ACCOUNT_REMOVE)) })
        identity.disable(identity.source(group), id)
    }

    /** Os direitos do perfil escolhido; sem perfil, nenhum. */
    private fun rights(company: CompanyId, profile: UUID?): Set<String> {
        if (profile == null) return emptySet()
        return (profiles.profile(company, profile) ?: notFound { PROFILE_MISSING }).rights
    }
}

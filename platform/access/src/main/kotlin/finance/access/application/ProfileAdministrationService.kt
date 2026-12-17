package finance.access.application

import finance.access.domain.AccessChange
import finance.access.domain.AdminProfile
import finance.access.domain.AuditAction
import finance.access.domain.ProfileInput
import finance.access.domain.profileHistory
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

internal const val PROFILE_MISSING = "Perfil não encontrado"

/** Administração dos perfis: conjuntos nomeados de permissões, com nome único na empresa. */
@Service
class ProfileAdministrationService(private val gate: AdministrationGate, private val profiles: ProfileRepository) {
    /** Um perfil novo, com o id do pedido ([request]): repeti-lo com os mesmos dados devolve o que ele já criou. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createProfile(actor: Actor, company: CompanyId, request: UUID?, input: ProfileInput): AdminProfile {
        gate.lockedGroup(actor, company)
        input.validate()
        val id = request ?: UUID.randomUUID()
        replayedCreation(profiles.profile(company, id), profiles.exists(id)) { it.replays(input) }?.let { return it }
        input.requireFreeName(id, profiles.profiles(company))
        profiles.create(company, id, input)
        gate.done(actor, id, mapOf(company to profileHistory(null, input)))
        return profile(company, id)
    }

    /** A mesma edição, reenviada por quem não recebeu a resposta, devolve o perfil como ela o deixou. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updateProfile(actor: Actor, company: CompanyId, id: UUID, revision: Int, input: ProfileInput): AdminProfile {
        gate.lockedGroup(actor, company)
        input.validate()
        val prior = profile(company, id)
        replayedEdit(prior, prior.revision, revision) { it.replaysEdit(input) }?.let { return it }
        requireRevision(prior.revision, revision)
        input.requireFreeName(id, profiles.profiles(company))
        profiles.update(company, id, input)
        gate.done(actor, id, mapOf(company to profileHistory(prior, input)))
        return profile(company, id)
    }

    /** Repetir a exclusão responde como a primeira vez a quem a fez. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun deleteProfile(actor: Actor, company: CompanyId, id: UUID, revision: Int) {
        gate.lockedGroup(actor, company)
        val prior = profiles.profile(company, id)
            ?: return gate.requireRemoved(actor, AuditAction.PROFILE_REMOVE, company, id) { PROFILE_MISSING }
        requireRevision(prior.revision, revision)
        profiles.remove(company, id)
        gate.done(actor, id, mapOf(company to listOf(AccessChange(AuditAction.PROFILE_REMOVE))))
    }

    private fun profile(company: CompanyId, id: UUID): AdminProfile = profiles.profile(company, id) ?: notFound { PROFILE_MISSING }
}

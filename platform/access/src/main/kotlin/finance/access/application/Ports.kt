package finance.access.application

import finance.access.domain.AdminProfile
import finance.access.domain.AuditEntry
import finance.access.domain.Authority
import finance.access.domain.CompanyEntry
import finance.access.domain.DirectoryPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PeopleSource
import finance.access.domain.PersonEntry
import finance.access.domain.PersonInput
import finance.access.domain.PersonRecord
import finance.access.domain.ProfileInput
import finance.access.domain.SignedAccount
import finance.access.domain.TenantAddress
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import finance.shared.kernel.Page
import finance.shared.kernel.Shown
import java.time.Duration
import java.time.ZoneId
import java.util.UUID

/** Clientes da instalação: cada grupo com o emissor e o endereço do seu login. */
interface TenantRepository {
    /** Realm do cliente ativo do emissor, ou nulo para emissor desconhecido ou cliente suspenso. */
    fun realm(issuer: String): String?

    /** Endereços dos clientes ativos; a escolha fica em [finance.access.domain.TenantLogins]. */
    fun addresses(): List<TenantAddress>

    /** Clientes da instalação, inclusive os suspensos. */
    fun count(): Int

    /** Onde as pessoas do cliente são cadastradas. */
    fun peopleSource(group: GroupId): PeopleSource
}

/** Quem é a conta e o que ela alcança em cada empresa de que participa. */
interface AuthorityRepository {
    /** A conta do emissor e do assunto do token; nula quando removida ou com o cliente dela suspenso. */
    fun account(actor: Actor): SignedAccount?

    /** Empresas em que a conta participa, por nome. */
    fun companies(account: UUID): List<CompanyEntry>

    /** A autoridade da conta em cada uma das [companies]; aquela de que ela não participa não está no mapa. */
    fun authorities(account: UUID, companies: Collection<CompanyId>): Map<CompanyId, Authority>
}

interface CompanyRepository {
    fun timeZone(company: CompanyId): ZoneId

    /** Bloqueia a linha da empresa até o fim da transação. */
    fun lock(company: CompanyId)

    /** Bloqueia o grupo dono da empresa: pessoas e logins são dele, e toda escrita da administração passa por aqui. */
    fun lockGroup(company: CompanyId)
}

/** Contas do grupo: cadastro e login, os mesmos em todas as empresas dele. */
interface AccountRepository {
    /** As pessoas da empresa, por nome; [search] acha nome ou login. */
    fun page(company: CompanyId, search: String?, cursor: String?): Page<PersonEntry>

    /** A pessoa na empresa, ou nula quando ela não participa dela. */
    fun person(company: CompanyId, account: UUID): PersonRecord?

    /** O nome de cada conta do grupo entre os [ids], inclusive a removida; o id que não é de conta fica de fora. */
    fun names(group: GroupId, ids: Set<UUID>): Map<UUID, Shown.Account>

    /** Se o id já é de uma conta, em qualquer empresa. */
    fun exists(account: UUID): Boolean

    /** Se o login já é de outra conta do emissor. */
    fun loginTaken(issuer: String, login: String, account: UUID): Boolean

    fun identity(account: UUID): Actor

    fun create(account: UUID, group: GroupId, identity: Actor, input: PersonInput)

    /** Tira da conta já removida o assunto da [identity], que é um só por conta: a mesma pessoa pode entrar de novo, numa conta nova. */
    fun releaseSubject(identity: Actor)

    fun rename(account: UUID, change: IdentityChange)

    /** Arquiva a conta, a tira de todas as empresas e libera o login e o e-mail. */
    fun remove(account: UUID)
}

/** A pessoa em cada empresa: administrador, perfil, regras pessoais e a revisão do cadastro. */
interface PersonPolicyRepository {
    /** Põe a pessoa na empresa, na primeira revisão. */
    fun create(company: CompanyId, account: UUID, input: PersonInput)

    /** Grava o papel, o perfil e as regras e avança a revisão. */
    fun update(company: CompanyId, account: UUID, input: PersonInput)

    /** Avança a revisão da pessoa nas outras empresas: o nome, o login ou o e-mail mudaram nelas também. */
    fun advanceOthers(company: CompanyId, account: UUID)

    fun companiesOf(account: UUID): List<CompanyId>

    fun administratorAnywhere(account: UUID): Boolean

    /** Quem administra cada uma das [companies], sem as contas removidas; a que não tem administrador não está no mapa. */
    fun administrators(companies: Collection<CompanyId>): Map<CompanyId, Set<UUID>>
}

/** Perfis de acesso da empresa e seus direitos. */
interface ProfileRepository {
    fun profiles(company: CompanyId): List<AdminProfile>

    fun profile(company: CompanyId, id: UUID): AdminProfile?

    /** Se o id já é de um perfil, em qualquer empresa. */
    fun exists(id: UUID): Boolean

    fun create(company: CompanyId, id: UUID, input: ProfileInput)

    /** Grava nome, descrição e direitos e avança a revisão do perfil e a de quem o usa. */
    fun update(company: CompanyId, id: UUID, input: ProfileInput)

    /** Arquiva o perfil e o tira de quem o usa, avançando a revisão dessas pessoas. */
    fun remove(company: CompanyId, id: UUID)
}

/**
 * Provedor de identidade que guarda logins e senhas. Falhas: recusa do cadastro (inválido), login ou e-mail em uso (conflito)
 * e provedor indisponível ou não configurado.
 */
interface DirectoryIdentity {
    /** Cria o login com a senha temporária e devolve o assunto do token. Repetida, só retoma o usuário ligado à [account]. */
    fun provision(issuer: String, account: UUID, input: PersonInput): String

    /** Quem tem exatamente este [login], ativo; nulo quando ninguém. Só lê. */
    fun find(issuer: String, login: String): DirectoryPerson?

    fun update(identity: Actor, change: IdentityChange)

    /** Desativa o login e libera o usuário e o e-mail dele. */
    fun disable(identity: Actor)
}

/** O histórico de acessos. As negativas passam por [DenialAudit]. */
interface AuditLog {
    /** O alvo começa pela empresa quando há uma; o registro completa emissor, nome, grupo, empresa e endereço de origem. */
    fun record(actor: Actor, action: Keyed, target: String, result: String, reason: String)

    /** Se o histórico já tem a [action] do [actor] neste [target], com o comando concluído. */
    fun recorded(actor: Actor, action: Keyed, target: String): Boolean

    /** Soma a negativa à última igual (mesma pessoa, ação e alvo) de dentro da [window]; falso quando não há uma. */
    fun countDenial(actor: Actor, action: Keyed, target: String, window: Duration): Boolean

    /** Linhas da empresa e as do grupo sem empresa (como o login), anteriores à linha [before], da mais recente para a mais antiga. */
    fun history(group: GroupId, company: CompanyId, before: Long?, limit: Int): List<AuditEntry>

    /** O nome dos perfis excluídos da empresa entre os [ids]; o que ainda existe a tela nomeia pelo diretório. */
    fun removedProfiles(company: CompanyId, ids: Set<UUID>): Map<UUID, String>
}

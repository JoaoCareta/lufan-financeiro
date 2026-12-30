package finance

import finance.access.api.RecordNames
import finance.access.application.AccountRepository
import finance.access.application.AdministrationGate
import finance.access.application.AdministrationQuery
import finance.access.application.AuditLog
import finance.access.application.AuthorityRepository
import finance.access.application.AuthorizationService
import finance.access.application.CompanyRepository
import finance.access.application.DenialAudit
import finance.access.application.DirectoryIdentity
import finance.access.application.PersonAdministrationService
import finance.access.application.PersonIdentity
import finance.access.application.PersonPolicyRepository
import finance.access.application.ProfileAdministrationService
import finance.access.application.ProfileRepository
import finance.access.application.TenantRepository
import finance.access.application.WorkContextQuery
import finance.access.domain.AUDIT_ALLOWED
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
import finance.access.domain.PersonRule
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
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Os serviços do Acesso sobre repositórios em memória, sem banco nem diretório. O [journal] guarda a ordem do que um comando
 * trava, grava, audita, publica e pede ao diretório. Com as pessoas no ERP ([source]), o diretório reprova o teste em que alguém
 * tenta gravar nele: a recusa não é uma falha do domínio, e nenhum teste a confunde com a regra.
 */
class AccessFixture {
    data class Account(val identity: Actor, val name: String, val login: String?, val email: String?)

    data class Policy(val administrator: Boolean, val profileId: UUID?, val rules: List<PersonRule>, val revision: Int = 1)

    val issuer = "https://login.example/realms/grupo"
    val group = GroupId("grupo")

    /** O único registro dos outros contextos, um parceiro. */
    val recordId = UUID(0, 8)
    val matriz = CompanyId("matriz")
    val filial = CompanyId("filial")

    val journal = mutableListOf<String>()
    val saved = mutableMapOf<UUID, Account>()
    val held = mutableMapOf<Pair<CompanyId, UUID>, Policy>()
    val profileRows = mutableMapOf<Pair<CompanyId, UUID>, AdminProfile>()
    var directoryRefusal: RuntimeException? = null
    var source = PeopleSource.OWN

    /** Quem tem login ativo no ERP, pelo login. */
    val signedUp = mutableMapOf<String, DirectoryPerson>()

    /** Cada linha do histórico como `ação alvo resultado motivo`. */
    val trail = mutableListOf<String>()

    private val authorities = object : AuthorityRepository {
        override fun account(actor: Actor) =
            saved.entries.find { it.value.identity == actor && it.value.login != null }?.let { SignedAccount(it.key, it.value.name) }

        override fun companies(account: UUID) =
            held.keys.filter { it.second == account }.map { (company) -> CompanyEntry(company, "Nome de $company", "Grupo", "UTC") }

        override fun authorities(account: UUID, companies: Collection<CompanyId>) = companies.mapNotNull { company ->
            held[company to account]?.let { policy ->
                val rights = policy.profileId?.let { profileRows.getValue(company to it).rights }.orEmpty()
                company to Authority(account, group, policy.administrator, policy.rules, rights)
            }
        }.toMap()
    }

    private val tenants = object : TenantRepository {
        override fun realm(issuer: String) = null

        override fun addresses() = listOf(TenantAddress("acme.example", "Acme", "acme", "https://login.example/realms/acme"))

        override fun count() = 2

        override fun peopleSource(group: GroupId) = source
    }

    val companies = object : CompanyRepository {
        override fun timeZone(company: CompanyId): ZoneId = ZoneId.of("America/Manaus")

        override fun lock(company: CompanyId) = note("trava $company")

        override fun lockGroup(company: CompanyId) = note("trava o grupo de $company")
    }

    private val accounts = object : AccountRepository {
        override fun page(company: CompanyId, search: String?, cursor: String?): Page<PersonEntry> = Page(
            held.filterKeys { it.first == company }.map { (key, policy) ->
                val account = saved.getValue(key.second)
                PersonEntry(key.second, account.name, account.login.orEmpty(), policy.administrator, policy.profileId)
            }.filter { search == null || search in it.name },
            cursor,
        )

        override fun person(company: CompanyId, account: UUID) = held[company to account]?.let { policy ->
            val row = saved.getValue(account)
            PersonRecord(account, row.name, row.login.orEmpty(), row.email.orEmpty(), policy.profileId, policy.revision)
        }

        override fun names(group: GroupId, ids: Set<UUID>) =
            saved.filterKeys { it in ids }.mapValues { Shown.Account(it.value.name, it.value.login == null) }

        override fun exists(account: UUID) = account in saved

        override fun loginTaken(issuer: String, login: String, account: UUID) =
            saved.any { it.key != account && it.value.identity.issuer == issuer && it.value.login == login }

        override fun identity(account: UUID) = saved.getValue(account).identity

        /** Como a chave única do banco: o assunto é de uma conta só, também o da removida. */
        override fun create(account: UUID, group: GroupId, identity: Actor, input: PersonInput) {
            check(saved.values.none { it.identity == identity }) { "assunto repetido: ${identity.subject}" }
            saved[account] = Account(identity, input.trimmedName, input.trimmedLogin, input.trimmedEmail)
            note("cria a conta")
        }

        override fun releaseSubject(identity: Actor) = saved.replaceAll { id, account ->
            if (account.identity == identity && account.login == null) account.copy(identity = Actor(issuer, "removido.$id")) else account
        }

        override fun rename(account: UUID, change: IdentityChange) {
            saved[account] = saved.getValue(account).copy(name = change.name, login = change.login, email = change.email)
            note("grava a conta")
        }

        override fun remove(account: UUID) {
            held.keys.removeIf { it.second == account }
            saved[account] = saved.getValue(account).copy(login = null, email = null)
            note("remove a conta")
        }
    }

    private val policies = object : PersonPolicyRepository {
        override fun create(company: CompanyId, account: UUID, input: PersonInput) {
            held[company to account] = Policy(input.administrator, input.profileId, input.rules)
            note("cria a pessoa")
        }

        override fun update(company: CompanyId, account: UUID, input: PersonInput) {
            val revision = held.getValue(company to account).revision + 1
            held[company to account] = Policy(input.administrator, input.profileId, input.rules, revision)
            note("grava a pessoa")
        }

        override fun advanceOthers(company: CompanyId, account: UUID) =
            held.replaceAll { (other, id), it -> if (id == account && other != company) it.copy(revision = it.revision + 1) else it }

        override fun companiesOf(account: UUID) = held.keys.filter { it.second == account }.map { it.first }

        override fun administratorAnywhere(account: UUID) = held.any { it.key.second == account && it.value.administrator }

        override fun administrators(companies: Collection<CompanyId>) = held.filter { it.value.administrator }.keys
            .filter { it.first in companies }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
    }

    private val profiles = object : ProfileRepository {
        override fun profiles(company: CompanyId) = profileRows.filterKeys { it.first == company }.values.toList()

        override fun profile(company: CompanyId, id: UUID) = profileRows[company to id]

        override fun exists(id: UUID) = profileRows.keys.any { it.second == id }

        override fun create(company: CompanyId, id: UUID, input: ProfileInput) = write(company, id, input, 1)

        override fun update(company: CompanyId, id: UUID, input: ProfileInput) =
            write(company, id, input, profileRows.getValue(company to id).revision + 1)

        private fun write(company: CompanyId, id: UUID, input: ProfileInput, revision: Int) {
            profileRows[company to id] = AdminProfile(id, input.trimmedName, input.trimmedDescription, input.rights, revision)
            note("grava o perfil")
        }

        override fun remove(company: CompanyId, id: UUID) {
            profileRows.remove(company to id)
            note("remove o perfil")
        }
    }

    private val directory = object : DirectoryIdentity {
        override fun provision(issuer: String, account: UUID, input: PersonInput) = "assunto-$account".also { call("cria o login") }

        override fun find(issuer: String, login: String): DirectoryPerson? {
            note("procura $login no ERP")
            directoryRefusal?.let { throw it }
            return signedUp[login]
        }

        override fun update(identity: Actor, change: IdentityChange) = call("muda o login de ${identity.subject}")

        override fun disable(identity: Actor) = call("desativa o login de ${identity.subject}")

        private fun call(what: String) {
            if (source == PeopleSource.SHARED) throw AssertionError("o login é do ERP, e o Financeiro $what")
            note(what)
            directoryRefusal?.let { throw it }
        }
    }

    /** A hora do histórico e a primeira de cada negativa que ainda soma. */
    var now: Instant = Instant.EPOCH

    val audit = object : AuditLog {
        private val firstDenied = mutableMapOf<Any, Instant>()

        private val recorded = mutableSetOf<Any>()

        override fun record(actor: Actor, action: Keyed, target: String, result: String, reason: String) {
            trail += "$action $target $result $reason"
            if (result == AUDIT_ALLOWED) recorded += Triple(actor, action, target)
            note("audita $action")
        }

        override fun recorded(actor: Actor, action: Keyed, target: String) = Triple(actor, action, target) in recorded

        override fun countDenial(actor: Actor, action: Keyed, target: String, window: Duration): Boolean {
            val denial = Triple(actor, action, target)
            val counted = firstDenied[denial]?.let { it >= now - window } ?: false
            if (!counted) firstDenied[denial] = now
            return counted
        }

        override fun history(group: GroupId, company: CompanyId, before: Long?, limit: Int) = trail.mapIndexed { index, line ->
            val (action, target, result, reason) = line.split(' ', limit = 4)
            AuditEntry(index + 1L, Instant.EPOCH, null, action, target, result, reason, null, 1, null)
        }.reversed().filter { it.id < (before ?: Long.MAX_VALUE) }.take(limit)

        override fun removedProfiles(company: CompanyId, ids: Set<UUID>) = (ids - saved.keys - recordId).associateWith { "Perfil antigo" }
    }

    private val records = RecordNames { _, ids -> (ids intersect setOf(recordId)).associateWith { "Papelaria" } }

    /** Os repositórios e o diretório, para um contexto do Spring montar os serviços sobre eles. */
    val ports: List<Any> = listOf(authorities, tenants, companies, accounts, policies, profiles, directory, audit, records)

    val denials = DenialAudit(audit)
    val authorization = AuthorizationService(authorities)
    val contexts = WorkContextQuery(authorities)
    private val gate = AdministrationGate(companies, accounts, authorities, authorization, audit) { note("publica $it") }
    val identity = PersonIdentity(accounts, policies, authorities, authorization, tenants, directory)
    val people = PersonAdministrationService(gate, identity, accounts, policies, profiles)
    val profileService = ProfileAdministrationService(gate, profiles)
    val query = AdministrationQuery(gate, accounts, profiles, authorization, audit, records, tenants)

    /** Põe uma pessoa em cada uma das [companies], como se já estivesse gravada, e devolve quem ela é. */
    fun person(id: UUID, login: String, companies: List<CompanyId>, administrator: Boolean = false): Actor {
        val actor = Actor(issuer, "assunto-$login")
        saved[id] = Account(actor, login.replaceFirstChar(Char::uppercase), login, "$login@x.example")
        for (company in companies) held[company to id] = Policy(administrator, null, emptyList())
        return actor
    }

    private fun note(what: String) {
        journal += what
    }
}

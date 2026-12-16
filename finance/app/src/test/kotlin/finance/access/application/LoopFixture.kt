package finance.access.application

import finance.access.domain.PersonInput
import finance.shared.kernel.CompanyId
import java.util.UUID

/**
 * Exemplo ruim do `HarnessSelfTest`: uma leitura por porta para cada elemento, direto num `map`, por um método num `for`
 * e com o nome de uma leitura que começa como um verbo de gravação (`removedProfiles`). Gravar em laço não é leitura.
 */
class LoopFixture(
    private val policies: PersonPolicyRepository,
    private val accounts: AccountRepository,
    private val audit: AuditLog,
    private val directory: DirectoryIdentity,
) {
    fun direct(people: List<UUID>) = people.map { policies.companiesOf(it) }

    fun indirect(company: CompanyId, people: List<UUID>) {
        for (person in people) load(company, person)
    }

    fun participle(companies: List<CompanyId>, ids: Set<UUID>) = companies.map { audit.removedProfiles(it, ids) }

    fun writes(issuer: String, people: Map<UUID, PersonInput>) = people.map { (id, input) -> directory.provision(issuer, id, input) }

    private fun load(company: CompanyId, person: UUID) = accounts.person(company, person)
}

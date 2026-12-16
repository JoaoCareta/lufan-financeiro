package finance.parties.api

import finance.shared.kernel.CompanyEvent
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Keyed
import java.util.UUID

/** Um parceiro da empresa. O id sozinho não basta para achá-lo: toda leitura leva também a [CompanyId]. */
@JvmInline
value class PartyId(val value: UUID)

/** O que o parceiro é para a empresa. Um mesmo parceiro pode ter mais de um papel. */
enum class PartyRole(override val key: String) : Keyed {
    CUSTOMER("customer"),
    SUPPLIER("supplier"),
    EMPLOYEE("employee"),
    ;

    override fun toString() = key
}

/** O parceiro como outro contexto o cita, sem documento nem contatos: eles dependem da permissão de quem pergunta. */
data class PartySummary(val id: PartyId, val name: String, val roles: Set<PartyRole>, val active: Boolean)

/** Os parceiros para os outros contextos. Não confere permissão: quem pergunta já autorizou o próprio comando. */
fun interface Parties {
    /**
     * Os parceiros da empresa entre os [ids], inclusive os inativos; o que não existe nela fica fora do mapa. Quem decide pela
     * situação ([PartySummary.active]) trava a empresa antes de perguntar: sem a trava, o parceiro pode ser inativado entre a
     * resposta e a gravação.
     */
    fun summaries(company: CompanyId, ids: Set<PartyId>): Map<PartyId, PartySummary>
}

/** Um parceiro da empresa foi cadastrado, alterado, inativado ou reativado. */
data class PartiesChanged(override val company: CompanyId) : CompanyEvent

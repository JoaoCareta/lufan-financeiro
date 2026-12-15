package finance.access.domain

import finance.access.api.Permission
import finance.shared.kernel.CompanyId
import java.util.UUID

/** Conta ativa que assina o pedido, com o nome que vai para o histórico. */
data class SignedAccount(val id: UUID, val name: String)

/** Empresa em que a conta participa, antes de aplicar a autoridade. */
data class CompanyEntry(val id: CompanyId, val name: String, val groupName: String, val timeZone: String) {
    fun openedBy(person: Authority) = WorkCompany(id, name, groupName, timeZone, person.advertised())
}

/** Empresa em que a conta trabalha, com as permissões que valem nela: elas montam o menu e os botões da tela. */
data class WorkCompany(val id: CompanyId, val name: String, val groupName: String, val timeZone: String, val actions: List<Permission>)

data class WorkContext(val accountId: UUID, val companies: List<WorkCompany>)

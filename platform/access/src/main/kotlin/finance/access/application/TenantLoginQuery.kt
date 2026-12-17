package finance.access.application

import finance.access.domain.TenantLogin
import finance.access.domain.TenantLogins
import finance.shared.kernel.notFound
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Qual cliente atende o endereço aberto, perguntado pela tela antes do login. */
@Service
class TenantLoginQuery(private val tenants: TenantRepository) {
    /** Um endereço desconhecido recebe só "Empresa não encontrada", sem revelar quais clientes existem. */
    @Transactional(readOnly = true)
    fun login(host: String): TenantLogin =
        TenantLogins.resolve(host, tenants.addresses(), tenants.count()) ?: notFound { "Empresa não encontrada" }
}

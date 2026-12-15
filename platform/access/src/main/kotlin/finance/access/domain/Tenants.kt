package finance.access.domain

/** Cliente público do login no realm de cada cliente; o mesmo em todos. */
private const val WEB_CLIENT = "financeiro-web"

/** O que a tela precisa para levar ao login do cliente: nome exibido, realm, endereço do provedor e cliente público. */
data class TenantLogin(val name: String, val realm: String, val authUrl: String, val clientId: String = WEB_CLIENT)

/** Cadastro de um cliente ativo; [host] é nulo quando ele ainda não tem endereço próprio. */
data class TenantAddress(val host: String?, val name: String, val realm: String, val issuer: String) {
    fun login() = TenantLogin(name, realm, authUrlOf(issuer, realm))
}

/** O endereço do provedor de identidade, que é o emissor sem o realm: ele pode não ser o endereço que a pessoa abriu. */
fun authUrlOf(issuer: String, realm: String): String {
    val path = "/realms/$realm"
    check(issuer.endsWith(path)) { "Emissor fora do padrão do realm" }
    return issuer.removeSuffix(path)
}

object TenantLogins {
    /**
     * O endereço conhecido leva ao seu cliente. Numa instalação com um cliente só, qualquer endereço leva a ele: não há
     * outro a revelar, e um proxy que reescreva o endereço não derruba o login. [total] conta também os suspensos: com
     * dois clientes e um suspenso, o ativo não passa a atender o endereço do outro.
     */
    fun resolve(host: String, active: List<TenantAddress>, total: Int): TenantLogin? {
        val client = active.singleOrNull { it.host.equals(host, ignoreCase = true) } ?: active.singleOrNull()?.takeIf { total == 1 }
        return client?.login()
    }
}

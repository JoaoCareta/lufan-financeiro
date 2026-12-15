package finance.access.adapters.web

import finance.access.application.TenantLoginQuery
import finance.access.domain.TenantLogin
import finance.shared.web.PublicRoute
import jakarta.servlet.http.HttpServletRequest
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** A tela pergunta, antes do login, qual empresa atende o endereço aberto e onde entrar. */
@RestController
class TenantController(private val tenants: TenantLoginQuery) {
    @PublicRoute
    @GetMapping("/api/tenant")
    fun tenant(request: HttpServletRequest): TenantLogin = tenants.login(host(request))

    /** Endereço pedido pelo navegador: o proxy local repassa o original em `X-Forwarded-Host`. */
    private fun host(request: HttpServletRequest): String {
        val forwarded = request.getHeader("X-Forwarded-Host")?.substringBefore(',')?.trim()
        return (forwarded?.ifEmpty { null } ?: request.serverName).substringBefore(':')
    }
}

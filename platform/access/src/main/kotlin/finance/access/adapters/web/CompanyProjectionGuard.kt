package finance.access.adapters.web

import finance.access.api.CompanyRoutes
import finance.access.api.ScopedProjection
import finance.access.application.AuthorizationService
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import finance.shared.web.currentActor
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.HandlerMapping

/**
 * Rotas de empresa sem [ScopedProjection] devolvem registros completos: a conta precisa da consulta e de todos os campos do
 * módulo que o controller declara em [CompanyRoutes]. Um controller sem a marca falha fechado para todos. Rotas com
 * [ScopedProjection] fazem as próprias verificações.
 */
class CompanyProjectionGuard(private val authorization: AuthorizationService) : HandlerInterceptor {
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val method = handler as? HandlerMethod ?: return true
        val scoped = method.getMethodAnnotation(ScopedProjection::class.java)
        if (scoped != null) return true
        val module = method.beanType.getAnnotation(CompanyRoutes::class.java)?.module
        authorization.requireWholeRecords(currentActor(), request.company(), module)
        return true
    }
}

/** A empresa do caminho `{company}`; uma rota sem ela falha fechada. */
internal fun HttpServletRequest.company(): CompanyId {
    val variables = getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) as? Map<*, *>
    return CompanyId(variables?.get("company") as? String ?: throw DomainError.Forbidden())
}

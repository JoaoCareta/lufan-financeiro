package finance.access.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.RequiresAction
import finance.access.application.AuthorizationService
import finance.access.application.WorkContextQuery
import finance.access.domain.WorkContext
import finance.shared.web.SignedInRoute
import finance.shared.web.currentActor
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Configuration
import org.springframework.core.MethodParameter
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.HandlerMethod
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

private const val ACCESS_ATTRIBUTE = "finance.access.grant"

/**
 * As verificações antes do handler: primeiro o [CompanyProjectionGuard], nas rotas de empresa, e depois [RequiresAction]. A
 * negativa interrompe o pedido antes da leitura do corpo.
 */
@Configuration
class AccessWeb(private val authorization: AuthorizationService) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(CompanyProjectionGuard(authorization)).addPathPatterns("/api/companies/**")
        registry.addInterceptor(RequiredActions(authorization))
    }

    override fun addArgumentResolvers(resolvers: MutableList<HandlerMethodArgumentResolver>) {
        resolvers.add(GrantedAccess())
    }
}

/** Exige as ações de [RequiresAction] e guarda a concessão para o parâmetro [CompanyAccess] do handler. */
class RequiredActions(private val authorization: AuthorizationService) : HandlerInterceptor {
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val required = (handler as? HandlerMethod)?.getMethodAnnotation(RequiresAction::class.java) ?: return true
        request.setAttribute(ACCESS_ATTRIBUTE, authorization.require(currentActor(), required.actions.toList(), request.company()))
        return true
    }
}

/** Entrega ao handler a concessão que [RequiredActions] guardou. */
class GrantedAccess : HandlerMethodArgumentResolver {
    override fun supportsParameter(parameter: MethodParameter) = parameter.parameterType == CompanyAccess::class.java

    override fun resolveArgument(
        parameter: MethodParameter,
        mavContainer: ModelAndViewContainer?,
        webRequest: NativeWebRequest,
        binderFactory: WebDataBinderFactory?,
    ): CompanyAccess = checkNotNull(webRequest.getAttribute(ACCESS_ATTRIBUTE, NativeWebRequest.SCOPE_REQUEST) as CompanyAccess?) {
        "Handler sem @RequiresAction recebeu CompanyAccess"
    }
}

@RestController
class WorkContextController(private val contexts: WorkContextQuery) {
    @SignedInRoute
    @GetMapping("/api/me/context")
    fun context(): WorkContext = contexts.context(currentActor())
}

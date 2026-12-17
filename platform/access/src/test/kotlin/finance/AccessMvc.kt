package finance

import finance.access.adapters.web.AccessWeb
import finance.access.adapters.web.AdministrationController
import finance.access.adapters.web.DeniedRoutes
import finance.access.adapters.web.TenantController
import finance.access.adapters.web.WorkContextController
import finance.access.application.AdministrationGate
import finance.access.application.AdministrationQuery
import finance.access.application.AuthorizationService
import finance.access.application.DenialAudit
import finance.access.application.PersonAdministrationService
import finance.access.application.PersonIdentity
import finance.access.application.ProfileAdministrationService
import finance.access.application.TenantLoginQuery
import finance.access.application.TenantRepository
import finance.access.application.WorkContextQuery
import finance.access.domain.TenantAddress
import finance.shared.kernel.Actor
import finance.shared.web.ErrorHandler
import finance.shared.web.ValueJson
import finance.shared.web.keyedEnums
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.mock.web.MockServletContext
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.EnableTransactionManagement
import org.springframework.transaction.support.AbstractPlatformTransactionManager
import org.springframework.transaction.support.DefaultTransactionStatus
import org.springframework.web.context.support.GenericWebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule

/**
 * As rotas do Acesso num contexto do Spring, com as transações ligadas e os serviços de verdade sobre os repositórios em
 * memória de [access]. Os [controllers] são rotas de outros contextos.
 */
class AccessMvc(access: AccessFixture, vararg controllers: Class<*>) {
    val json: JsonMapper = JsonMapper.builder().addModule(KotlinModule.Builder().build()).addModule(ValueJson().kernelValues())
        .keyedEnums().build()
    val transactions = HeldConnections()

    private val mvc = GenericWebApplicationContext(MockServletContext()).apply {
        AnnotatedBeanDefinitionReader(this).register(Module::class.java, *controllers)
        (access.ports + Tenants() + Json(json) + transactions).forEach { beanFactory.registerSingleton(it.javaClass.name, it) }
        refresh()
    }.let { MockMvcBuilders.webAppContextSetup(it).build() }

    @EnableWebMvc
    @EnableTransactionManagement(proxyTargetClass = true)
    @Import(
        AccessWeb::class, DeniedRoutes::class, ErrorHandler::class,
        WorkContextController::class, TenantController::class, AdministrationController::class,
        AuthorizationService::class, DenialAudit::class, WorkContextQuery::class, TenantLoginQuery::class,
        AdministrationGate::class, AdministrationQuery::class, PersonIdentity::class,
        PersonAdministrationService::class, ProfileAdministrationService::class,
    )
    class Module

    class Json(private val mapper: JsonMapper) : WebMvcConfigurer {
        override fun configureMessageConverters(builder: HttpMessageConverters.ServerBuilder) {
            builder.withJsonConverter(JacksonJsonHttpMessageConverter(mapper))
        }
    }

    private class Tenants : TenantRepository {
        override fun realm(issuer: String) = null

        override fun addresses() = listOf(TenantAddress("acme.example", "Acme", "acme", "https://login.example/realms/acme"))

        override fun count() = 2
    }

    fun signIn(actor: Actor) {
        val jwt = Jwt.withTokenValue("t").header("alg", "none").issuer(actor.issuer).subject(actor.subject).build()
        SecurityContextHolder.getContext().authentication = JwtAuthenticationToken(jwt)
    }

    fun signOut() = SecurityContextHolder.clearContext()

    fun call(method: String, path: String, body: String? = null, host: String? = null): Pair<Int, String> {
        val request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path)
        body?.let { request.contentType("application/json").content(it) }
        host?.let { request.header("X-Forwarded-Host", it) }
        val response = mvc.perform(request).andReturn().response
        return response.status to response.getContentAsString(Charsets.UTF_8)
    }
}

/**
 * Transações sem banco, que contam as conexões: cada uma aberta segura a sua até terminar. [most] é o maior número visto, e
 * [openings] diz como termina cada próxima abertura: a falha que ela lança, ou nulo quando abre.
 */
class HeldConnections : AbstractPlatformTransactionManager() {
    private var held = 0
    var most = 0
    val openings = ArrayDeque<RuntimeException?>()

    override fun doGetTransaction() = Any()

    override fun isExistingTransaction(transaction: Any) = held > 0

    override fun doBegin(transaction: Any, definition: TransactionDefinition) {
        openings.removeFirstOrNull()?.let { throw it }
        held++
        most = maxOf(most, held)
    }

    override fun doSuspend(transaction: Any) = transaction

    override fun doResume(transaction: Any?, suspendedResources: Any) = Unit

    override fun doCommit(status: DefaultTransactionStatus) = Unit

    override fun doRollback(status: DefaultTransactionStatus) = Unit

    override fun doSetRollbackOnly(status: DefaultTransactionStatus) = Unit

    override fun doCleanupAfterCompletion(transaction: Any) {
        held--
    }
}

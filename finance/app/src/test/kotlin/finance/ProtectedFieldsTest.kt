package finance

import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.portrait.Route
import finance.portrait.RouteSamples
import finance.portrait.routes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import java.util.UUID

/**
 * O campo protegido some da resposta de quem só não tem a permissão dele (`<módulo>.data.<campo>`). As permissões e as rotas do módulo
 * de cada uma são descobertas, e o contexto novo entra sozinho. O relatório mostra campos de outros módulos, e diz quais em [REPORTED].
 * Confere que a resposta muda, e não que todo o protegido sumiu: isso é do teste de campos de cada contexto, como o
 * [CompanyFieldProjectionTest].
 */
@Tag("rule")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProtectedFieldsTest @Autowired constructor(
    private val mvc: MockMvc,
    private val db: JdbcTemplate,
    @param:Qualifier("requestMappingHandlerMapping") private val mapping: RequestMappingHandlerMapping,
) {
    private fun person(rights: List<Permission>) = db.createAccount().also { db.join(Demo.COMPANY, it, *rights.toTypedArray()) }

    /** As rotas do módulo que respondem com um registro: a que exclui não devolve nenhum. */
    private fun routesOf(module: String) = mapping.routes()
        .filter { it.handler.beanType.getAnnotation(CompanyRoutes::class.java)?.module?.key == module && it.method != "DELETE" }
        .also { assertTrue(it.isNotEmpty(), "nenhuma rota do módulo $module") }

    private fun answer(route: Route, by: UUID): String {
        val response = mvc.request(HttpMethod.valueOf(route.method), RouteSamples.fill(route.path, Demo.COMPANY)) {
            with(Demo.token(by))
            contentType = APPLICATION_JSON
            content = RouteSamples.body(route.method, route.path)
        }.andReturn().response
        return "${response.status} ${response.getContentAsString(Charsets.UTF_8)}"
    }

    private val Route.name get() = path.substringAfterLast('/')

    @Test fun everyProtectedFieldChangesTheAnswer() {
        val reports = routesOf(Permission.REPORTS_OPEN.module)
        assertEquals(REPORTED.keys, reports.map { it.name }.toSet(), "diga em REPORTED que campos protegidos cada relatório mostra")
        val cases = Permission.entries.filter { ".data." in it.key }.flatMap { field ->
            val rights = Permission.entries.filter { it.module == field.module || it == Permission.REPORTS_OPEN }
            val people = listOf(rights, rights, rights - field).map(::person)
            (routesOf(field.module) + reports.filter { field in REPORTED.getValue(it.name) }).map { Triple(field, it, people) }
        }
        // As leituras vêm antes: a gravação muda o registro que elas mostram.
        val answers = cases.sortedBy { (_, route) -> route.method != "GET" }.map { (field, route, people) ->
            val (whole, again, without) = people.map { answer(route, it) }
            Answers("${route.key} sem ${field.key}", whole, again, without)
        }
        assertEquals(emptyList<String>(), everyProtectedFieldChangesTheAnswer(answers))
    }

    /** O que a rota respondeu a duas pessoas com todas as permissões do módulo ([whole] e [again]) e a uma sem a do campo ([without]). */
    class Answers(val case: String, val whole: String, val again: String, val without: String)

    companion object {
        /** Todo relatório, com os campos protegidos dos outros módulos que ele mostra. */
        private val REPORTED = mapOf(
            "income-statement" to emptySet(),
            "cash-flow" to setOf(Permission.TREASURY_BALANCES),
            "dashboard" to setOf(Permission.TREASURY_BALANCES),
        )

        /** A resposta que muda sozinha, e a que nem quem tem tudo recebe, não provariam nada: reprovam também. */
        fun everyProtectedFieldChangesTheAnswer(answers: List<Answers>): List<String> = answers.mapNotNull {
            when {
                !it.whole.startsWith("2") -> "${it.case}: quem tem tudo recebe ${it.whole}; corrija a amostra em RouteSamples"
                it.whole != it.again -> "${it.case}: a resposta muda de uma pessoa para outra com as mesmas permissões"
                it.whole == it.without -> "${it.case}: a resposta é a mesma. Ou o campo vaza, ou a rota não o mostra: aí diga aqui por quê"
                else -> null
            }
        }
    }
}

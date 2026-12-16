package finance.sample.adapters.web

import finance.sample.application.ReadQueriesFixture
import finance.sample.application.ReadRepositoryFixture
import finance.sample.application.WholeReadQueriesFixture
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.HandlerInterceptor

/** Exemplos do `HarnessSelfTest`: as consultas boas, o comando e as consultas que gravariam. */
@Profile("harness-fixture")
@RestController
@RequestMapping("/api/reads-fixture")
class ReadsFixture(
    private val queries: ReadQueriesFixture,
    private val whole: WholeReadQueriesFixture,
    private val repository: ReadRepositoryFixture,
) {
    @GetMapping("/good")
    fun good() = queries.read()

    @GetMapping("/good-by-class")
    fun goodByClass() = whole.read()

    @PostMapping
    fun write() = queries.command()

    @GetMapping("/command")
    fun readsByCommand() = queries.command()

    @GetMapping("/lambda")
    fun readsInLambda() = later { queries.loose() }

    @GetMapping("/unopened")
    fun readsUnopened() = queries.unopened()

    /** Sem método declarado, a rota atende também ao `GET`. */
    @RequestMapping("/any")
    fun readsByRepository() = repository.settle()

    private fun later(read: () -> Unit) = read()
}

/** Exemplo ruim: o interceptador grava antes de toda rota, a consulta inclusive. */
class WritingInterceptorFixture(private val queries: ReadQueriesFixture) : HandlerInterceptor {
    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        queries.command()
        return true
    }
}

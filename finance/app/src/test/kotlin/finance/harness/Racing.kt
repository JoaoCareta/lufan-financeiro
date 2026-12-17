package finance.harness

import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Um comando de uma corrida: o método, o caminho, o corpo JSON, quando há, e quem o envia, quando não é o ator da corrida. */
data class Command(val method: HttpMethod, val path: String, val body: String? = null, val actor: RequestPostProcessor? = null)

/** Solta os [commands] juntos, atrás de uma barreira, como [actor] (ou o do comando), e devolve os status em ordem crescente. */
fun MockMvc.race(actor: RequestPostProcessor, vararg commands: Command): List<Int> =
    raceAnswers(actor, *commands).map { it.status }.sorted()

/** Como [race], com a resposta de cada comando na ordem deles: para conferir quem recusou, a regra ou a chave única do banco. */
fun MockMvc.raceAnswers(actor: RequestPostProcessor, vararg commands: Command): List<MockHttpServletResponse> {
    val barrier = CyclicBarrier(commands.size)
    return Executors.newFixedThreadPool(commands.size).use { pool ->
        pool.invokeAll(
            commands.map { command ->
                Callable {
                    val request = MockMvcRequestBuilders.request(command.method, command.path).with(command.actor ?: actor)
                    command.body?.let { request.contentType(MediaType.APPLICATION_JSON).content(it) }
                    barrier.await(RACE_SECONDS, TimeUnit.SECONDS)
                    perform(request).andReturn().response
                }
            },
        ).map { it.get(RACE_SECONDS * 2, TimeUnit.SECONDS) }
    }
}

private const val RACE_SECONDS = 15L

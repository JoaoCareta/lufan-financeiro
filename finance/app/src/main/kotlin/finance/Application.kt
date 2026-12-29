package finance

import finance.access.api.RecordNames
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.time.Clock

@SpringBootApplication
class Application {
    /** Relógio da aplicação em UTC. Os testes podem substituí-lo para fixar o instante dos registros. */
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    /** Os nomes que o histórico mostra, de todos os contextos: uma consulta a cada um ([contexts]) por página, e nunca uma por linha. */
    @Bean
    @Primary
    fun recordNames(contexts: List<RecordNames>) =
        RecordNames { company, ids -> contexts.flatMap { it.names(company, ids).toList() }.toMap() }
}

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}

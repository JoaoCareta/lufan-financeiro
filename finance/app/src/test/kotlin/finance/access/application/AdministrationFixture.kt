package finance.access.application

import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.annotation.Transactional

/** Exemplos ruins do `HarnessSelfTest` na administração de acesso. */
class AdministrationFixture {
    /** Comando que não fecha pelo `AdministrationGate.done`, numa classe de nome qualquer. */
    class UngatedFixture {
        @Transactional
        fun rename() = Unit
    }

    /** O mesmo, com a transação na classe inteira. */
    @Transactional
    class WholeUngatedFixture {
        fun rename() = Unit
    }

    /** Publica o fato à mão, sem o portão. */
    class PublisherFixture(private val events: ApplicationEventPublisher) {
        fun announce() = events.publishEvent("fato")
    }
}

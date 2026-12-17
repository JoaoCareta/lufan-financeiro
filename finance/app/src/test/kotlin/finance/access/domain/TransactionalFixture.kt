package finance.access.domain

import org.springframework.transaction.annotation.Transactional

/** Exemplo ruim do `HarnessSelfTest`: transação e Spring no domínio. */
class TransactionalFixture {
    @Transactional
    fun run() = Unit
}

/** O mesmo, com a transação na classe inteira. */
@Transactional
class WholeTransactionalFixture

package finance.sample.application

import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** Porta de repositório do contexto de exemplo. */
interface ReadRepositoryFixture {
    fun settle()
}

/**
 * Exemplos do `HarnessSelfTest`: o caso de uso que só lê, e os que uma consulta não pode chamar, com a transação que grava, sem
 * transação nenhuma e com a que não abre. O perfil, que nunca é ligado, tira as classes do contexto Spring dos testes de integração.
 */
@Profile("harness-fixture")
@Service
class ReadQueriesFixture {
    @Transactional(readOnly = true)
    fun read(limit: Int = 1) = limit

    @Transactional
    fun command() = Unit

    fun loose() = Unit

    /** Sem transação aberta, `SUPPORTS` não abre nenhuma, e o `readOnly` não chega ao banco. */
    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    fun unopened() = Unit
}

/** Exemplo bom: a transação só de leitura na classe inteira. */
@Profile("harness-fixture")
@Service
@Transactional(readOnly = true)
class WholeReadQueriesFixture {
    fun read() = Unit
}

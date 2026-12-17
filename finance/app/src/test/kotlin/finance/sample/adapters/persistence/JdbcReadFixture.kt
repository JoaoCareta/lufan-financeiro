package finance.sample.adapters.persistence

import finance.sample.application.ReadRepositoryFixture
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Repository

/** Exemplo do `HarnessSelfTest`: o repositório que um controller chama direto, pela porta, sem caso de uso nem transação. */
@Profile("harness-fixture")
@Repository
class JdbcReadFixture : ReadRepositoryFixture {
    override fun settle() = Unit
}

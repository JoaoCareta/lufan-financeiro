package finance

import finance.shared.adapters.persistence.SchemaModule
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Os módulos de esquema que sobem depois da plataforma. Por ora há só a demonstração (`seed/demo`), com `FINANCE_DEMO=true`:
 * ela encontra as tabelas da plataforma e começa o histórico numa linha de base V0. Os grupos dela só entram com o emissor e as
 * chaves do login: sem eles, a aplicação não sobe.
 */
@Configuration
class FinanceSchema {
    @Bean
    @ConditionalOnBooleanProperty("FINANCE_DEMO")
    fun demoSchemaModule(@Value("\${FINANCE_DEMO_ISSUER:}") issuer: String, @Value("\${FINANCE_DEMO_JWKS:}") jwks: String): SchemaModule {
        check(issuer.isNotBlank() && jwks.isNotBlank()) { "FINANCE_DEMO=true exige FINANCE_DEMO_ISSUER e FINANCE_DEMO_JWKS" }
        return SchemaModule("demo", "seed/demo", order = 30, baseline = true)
    }
}

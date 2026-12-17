package finance

import finance.shared.adapters.persistence.SchemaModule
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Os módulos de esquema que sobem depois da plataforma: as tabelas dos contextos do produto (`db/finance`) e, com
 * `FINANCE_DEMO=true`, a demonstração (`seed/demo`), que grava nas duas. Cada um encontra as tabelas do anterior e começa o
 * histórico numa linha de base V0. Os grupos da demonstração só entram com o emissor e as chaves do login: sem eles, a
 * aplicação não sobe.
 */
@Configuration
class FinanceSchema {
    @Bean
    fun financeSchemaModule() = SchemaModule("finance", "db/finance", order = 20, baseline = true)

    @Bean
    @ConditionalOnBooleanProperty("FINANCE_DEMO")
    fun demoSchemaModule(@Value("\${FINANCE_DEMO_ISSUER:}") issuer: String, @Value("\${FINANCE_DEMO_JWKS:}") jwks: String): SchemaModule {
        check(issuer.isNotBlank() && jwks.isNotBlank()) { "FINANCE_DEMO=true exige FINANCE_DEMO_ISSUER e FINANCE_DEMO_JWKS" }
        return SchemaModule("demo", "seed/demo", order = 30, baseline = true)
    }
}

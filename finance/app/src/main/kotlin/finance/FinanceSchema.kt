package finance

import finance.shared.adapters.persistence.SchemaModule
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Os módulos de esquema que sobem depois da plataforma. Por ora há só a demonstração (`seed/demo`), com `FINANCE_DEMO=true`:
 * ela encontra as tabelas da plataforma e começa o histórico numa linha de base V0.
 */
@Configuration
class FinanceSchema {
    @Bean
    @ConditionalOnBooleanProperty("FINANCE_DEMO")
    fun demoSchemaModule() = SchemaModule("demo", "seed/demo", order = 30, baseline = true)
}

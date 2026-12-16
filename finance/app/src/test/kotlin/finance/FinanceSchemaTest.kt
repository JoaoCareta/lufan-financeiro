package finance

import finance.shared.adapters.persistence.SchemaModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.env.StandardEnvironment

/** A demonstração só entra com `FINANCE_DEMO=true`, com linha de base. */
@Tag("unit")
class FinanceSchemaTest {
    private fun registered(vararg properties: String): List<SchemaModule> {
        var modules = emptyList<SchemaModule>()
        // Sem as variáveis de ambiente da máquina: o estágio que roda o teste pode ter FINANCE_DEMO ligado.
        ApplicationContextRunner().withUserConfiguration(FinanceSchema::class.java).withPropertyValues(*properties)
            .withInitializer { it.environment.propertySources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME) }
            .run { context -> modules = context.getBeansOfType(SchemaModule::class.java).values.sortedBy { it.order } }
        return modules
    }

    @Test fun demoOnlyWhenEnabled() {
        assertEquals(emptyList<SchemaModule>(), registered())
        assertEquals(emptyList<SchemaModule>(), registered("FINANCE_DEMO=false"))
        assertEquals(listOf(SchemaModule("demo", "seed/demo", 30, baseline = true)), registered("FINANCE_DEMO=true"))
    }
}

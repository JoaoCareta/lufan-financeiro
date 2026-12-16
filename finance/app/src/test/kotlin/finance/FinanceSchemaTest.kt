package finance

import finance.shared.adapters.persistence.SchemaModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.env.StandardEnvironment

/** A demonstração só entra com `FINANCE_DEMO=true`, com linha de base e com o login dos grupos dela configurado. */
@Tag("unit")
class FinanceSchemaTest {
    private val login =
        arrayOf("FINANCE_DEMO_ISSUER=https://login.example/realms/demonstracao", "FINANCE_DEMO_JWKS=https://login.example/certs")

    /** Sem as variáveis de ambiente da máquina: o estágio que roda o teste pode ter FINANCE_DEMO ligado. */
    private fun <T : Any> started(vararg properties: String, read: (AssertableApplicationContext) -> T): T {
        lateinit var result: T
        ApplicationContextRunner().withUserConfiguration(FinanceSchema::class.java).withPropertyValues(*properties)
            .withInitializer { it.environment.propertySources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME) }
            .run { context -> result = read(context) }
        return result
    }

    private fun registered(vararg properties: String): List<SchemaModule> =
        started(*properties) { context -> context.getBeansOfType(SchemaModule::class.java).values.sortedBy { it.order } }

    @Test fun demoOnlyWhenEnabled() {
        val finance = SchemaModule("finance", "db/finance", 20, baseline = true)
        assertEquals(listOf(finance), registered())
        assertEquals(listOf(finance), registered("FINANCE_DEMO=false"))
        assertEquals(listOf(finance, SchemaModule("demo", "seed/demo", 30, baseline = true)), registered("FINANCE_DEMO=true", *login))
    }

    @Test fun demoWithoutItsLoginDoesNotStart() {
        for (present in listOf(emptyArray(), arrayOf(login[0]), arrayOf(login[1]), arrayOf(login[0], "FINANCE_DEMO_JWKS="))) {
            val failure = started("FINANCE_DEMO=true", *present) { context -> checkNotNull(context.startupFailure).stackTraceToString() }
            assertTrue("exige FINANCE_DEMO_ISSUER e FINANCE_DEMO_JWKS" in failure, failure)
        }
    }
}

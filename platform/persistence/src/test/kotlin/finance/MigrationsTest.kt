package finance

import finance.shared.adapters.persistence.Migrations
import finance.shared.adapters.persistence.SchemaModule
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Um Flyway por módulo registrado, na ordem; só a plataforma recusa banco sem histórico; chaves únicas. */
@Tag("unit")
class MigrationsTest {
    private val platform = SchemaModule("platform", "db/platform", 10, baseline = false)
    private val finance = SchemaModule("finance", "db/finance", 20, baseline = true)
    private val demo = SchemaModule("demo", "seed/demo", 30, baseline = true)

    private fun migrations(vararg modules: SchemaModule) = Migrations(Flyway.configure().load(), modules.toList(), "classpath:")

    @Test fun platformFirstAndOnlyItRefusesAnUnknownDatabase() {
        val modules = migrations(demo, finance, platform).modules.map { it.configuration }
        assertEquals(listOf("flyway_history_platform", "flyway_history_finance", "flyway_history_demo"), modules.map { it.table })
        assertEquals(listOf(false, true, true), modules.map { it.isBaselineOnMigrate })
        assertEquals(listOf("0", "0"), modules.drop(1).map { it.baselineVersion.version })
        assertEquals(setOf("classpath:db/finance", "classpath:db/callback"), modules[1].locations.map { it.toString() }.toSet())
    }

    @Test fun twoModulesWithTheSameKeyAreRefused() {
        val error = assertThrows<IllegalArgumentException> {
            migrations(platform, finance, finance.copy(location = "db/other", order = 40))
        }
        assertEquals("Módulos de esquema com a mesma chave: [finance]", error.message)
    }
}

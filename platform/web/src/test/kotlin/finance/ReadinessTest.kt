package finance

import finance.shared.adapters.persistence.DatabaseStatus
import finance.shared.adapters.persistence.Migrations
import finance.shared.web.DirectoryStatus
import finance.shared.web.Readiness
import org.flywaydb.core.Flyway
import org.flywaydb.core.api.MigrationInfo
import org.flywaydb.core.api.MigrationInfoService
import org.flywaydb.core.api.MigrationState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.springframework.jdbc.CannotGetJdbcConnectionException
import org.springframework.jdbc.core.JdbcTemplate

/** A API só se declara pronta com migrações aplicadas em cada módulo, nenhuma falhada, o diretório configurado e o banco respondendo. */
@Tag("unit")
class ReadinessTest {
    private val db = mock(JdbcTemplate::class.java)

    private fun module(vararg states: MigrationState): Flyway {
        val applied = states.map { state -> mock(MigrationInfo::class.java).also { doReturn(state).`when`(it).state } }
        val info = mock(MigrationInfoService::class.java).also { doReturn(applied.toTypedArray()).`when`(it).applied() }
        return mock(Flyway::class.java).also { doReturn(info).`when`(it).info() }
    }

    private fun readiness(configured: Boolean, vararg states: MigrationState) =
        readiness(configured, module(*states), module(MigrationState.SUCCESS))

    private fun readiness(configured: Boolean, vararg modules: Flyway): Readiness {
        val migrations = mock(Migrations::class.java).also { doReturn(modules.toList()).`when`(it).modules }
        return Readiness(
            DatabaseStatus(migrations, db),
            object : DirectoryStatus {
                override val configured = configured
            },
        )
    }

    @Test fun readyOnlyWithMigrationsAndDirectory() {
        val ready = readiness(true, MigrationState.SUCCESS, MigrationState.SUCCESS).ready()
        assertEquals(200, ready.statusCode.value())
        assertEquals(mapOf("ready" to true), ready.body)
        assertEquals(mapOf("migrations" to 2, "directoryConfigured" to true), readiness(true, MigrationState.SUCCESS).detail())
    }

    @Test fun notReadyWithoutAppliedMigrationsOrDirectory() {
        val noMigrations = readiness(true, MigrationState.FAILED, MigrationState.PENDING).ready()
        assertEquals(503, noMigrations.statusCode.value())
        assertEquals(mapOf("ready" to false), noMigrations.body)
        assertEquals(503, readiness(false, MigrationState.SUCCESS).ready().statusCode.value())
    }

    @Test fun notReadyWithAFailedMigration() {
        val ready = readiness(true, MigrationState.SUCCESS, MigrationState.FAILED).ready()
        assertEquals(503, ready.statusCode.value())
        assertEquals(mapOf("ready" to false), ready.body)
    }

    @Test fun aFailedMigrationOfANewerVersionDoesNotCount() {
        assertEquals(200, readiness(true, MigrationState.SUCCESS, MigrationState.FUTURE_FAILED).ready().statusCode.value())
        assertEquals(503, readiness(true, MigrationState.FUTURE_FAILED).ready().statusCode.value())
        assertEquals(503, readiness(true, MigrationState.SUCCESS, MigrationState.MISSING_FAILED).ready().statusCode.value())
    }

    @Test fun notReadyWhileAnyModuleLacksMigrations() {
        val ready = readiness(true, module(MigrationState.SUCCESS), module(MigrationState.PENDING)).ready()
        assertEquals(503, ready.statusCode.value())
    }

    /** A rota é pública: perguntar ao Flyway a cada pedido abriria, fora do pool, conexões à vontade de qualquer um. */
    @Test fun theMigrationsAreReadOnceAtTheStart() {
        val platform = module(MigrationState.SUCCESS)
        val readiness = readiness(true, platform)
        repeat(3) { readiness.ready() }
        readiness.detail()
        verify(platform, times(1)).info()
    }

    @Test fun notReadyWithoutTheDatabase() {
        val readiness = readiness(true, MigrationState.SUCCESS)
        doThrow(CannotGetJdbcConnectionException("sem banco")).`when`(db).execute("select 1")
        val ready = readiness.ready()
        assertEquals(503, ready.statusCode.value())
        assertEquals(mapOf("ready" to false), ready.body)
    }
}

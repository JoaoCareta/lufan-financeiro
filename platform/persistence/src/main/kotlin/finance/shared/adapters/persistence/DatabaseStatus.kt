package finance.shared.adapters.persistence

import org.flywaydb.core.api.MigrationState
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/**
 * O estado do banco para o sinal de prontidão. As migrações só correm na subida, antes de o [db] existir, e por isso são lidas uma
 * vez: a rota que pergunta é pública, e cada leitura do Flyway abre conexões fora do pool.
 */
@Component
class DatabaseStatus(migrations: Migrations, private val db: JdbcTemplate) {
    /** As migrações de cada módulo do banco: plataforma, financeiro e, se ligada, a demonstração. */
    private val modules: List<List<MigrationState>> = migrations.modules.map { module -> module.info().applied().map { it.state } }

    /** Quantas migrações foram aplicadas, em todos os módulos. */
    val applied: Int = modules.sumOf(::appliedIn)

    /**
     * Cada módulo precisa de migrações aplicadas e de nenhuma falhada. A que falhou numa versão mais nova não conta: depois da
     * volta, a versão no ar não a conhece nem depende dela, e contá-la impediria a própria volta de ficar pronta.
     */
    private val migrated = modules.all { module ->
        appliedIn(module) > 0 && module.none { it.isFailed && it != MigrationState.FUTURE_FAILED }
    }

    fun ready(): Boolean = migrated && answers()

    private fun appliedIn(module: List<MigrationState>) = module.count { it.isApplied && !it.isFailed }

    private fun answers() = try {
        db.execute("select 1")
        true
    } catch (_: DataAccessException) {
        false
    }
}

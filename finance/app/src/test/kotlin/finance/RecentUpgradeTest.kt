package finance

import finance.access.application.AdministrationQuery
import finance.access.domain.PermissionCatalog
import finance.shared.adapters.persistence.Migrations
import finance.shared.adapters.persistence.one
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import java.io.File

/**
 * Ensaio de `upgrade.ps1`: `install` cria o banco com as migrações da versão anterior e anota quantos registros há em cada
 * tabela; `check` sobe a versão atual sobre o mesmo banco e confere esquema, registros e leituras. Os históricos do Flyway
 * ficam fora da conta.
 *
 * Nas tabelas de direitos ele anota cada linha, com todas as colunas, em vez da contagem: toda linha anotada tem de continuar lá, e
 * linhas novas são aceitas só com um direito que ninguém tinha, porque a demonstração dá aos perfis dela a permissão de cada contexto
 * novo. Trocar um direito por outro, que a contagem não veria, reprova. Só entram as chaves do catálogo: a que sai dele sai também do
 * banco, numa correção de dados própria.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "FINANCE_RECENT_UPGRADE", matches = "install|check")
class RecentUpgradeTest @Autowired constructor(val db: JdbcTemplate, val migrations: Migrations, val administration: AdministrationQuery) {
    private val file = File(System.getenv("FINANCE_RECENT_COUNTS"))

    /** Uma linha por tabela, com a contagem, ou, nas de direitos, uma por registro. */
    private fun records(): List<String> = db.queryForList(
        "select table_name from information_schema.tables where table_schema = database() and table_type = 'BASE TABLE' " +
            "and table_name not like 'flyway\\_%'",
        String::class.java,
    ).filterNotNull().flatMap { table ->
        if (table in RIGHTS) {
            db.queryForList("select * from `$table`").filter { it["permission_key"] in PermissionCatalog.keys }.map { "$table $it" }
        } else {
            listOf("$table=${db.one("select count(*) from `$table`", Long::class.java)}")
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "FINANCE_RECENT_UPGRADE", matches = "install")
    fun recordsTheRecentInstallation() {
        val records = records()
        for (table in RIGHTS) {
            assertTrue(records.any { it.startsWith("$table ") }, "A instalação recente precisa de registros em $table para o ensaio")
        }
        file.writeText(records.joinToString("\n"))
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "FINANCE_RECENT_UPGRADE", matches = "check")
    fun migratesTheRecentInstallationToTheCurrentSchema() {
        for (module in migrations.modules) {
            val info = module.info()
            assertEquals(emptyList<String>(), info.pending().map { it.script })
            assertEquals(info.all().mapNotNull { it.version }.max(), info.current().version)
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "FINANCE_RECENT_UPGRADE", matches = "check")
    fun keepsEveryRecordOfTheRecentInstallation() {
        assertEquals(emptyList<String>(), changed(file.readLines(), records()))
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "FINANCE_RECENT_UPGRADE", matches = "check")
    fun readsEveryCompanyAfterTheUpgrade() {
        val administrators = db.query(
            "select p.company_id,a.issuer,a.subject from user_policy p join account a on a.id=p.account_id where p.administrator",
        ) { row, _ -> CompanyId(row.getString(1)) to Actor(row.getString(2), row.getString(3)) }
        assertTrue(administrators.isNotEmpty())
        for ((company, administrator) in administrators) {
            administration.view(administrator, company)
            administration.history(administrator, company, null)
            for (entry in administration.people(administrator, company, null, null).items) {
                administration.person(administrator, company, entry.id)
            }
        }
    }

    companion object {
        /** Tabelas que guardam chaves de permissão. */
        private val RIGHTS = setOf("person_rule", "access_profile_right")

        private val right = Regex("""\bpermission_key=([\w.]+)""")

        private fun rightOf(row: String) = right.find(row)?.groupValues?.get(1)

        /**
         * O que foi anotado [before] e não está igual [after] (a linha de direito que sumiu, ou a tabela com outra contagem), e a linha
         * nova de um direito que já existia: a atualização não alarga o acesso de ninguém ao que ele já não via.
         */
        fun changed(before: List<String>, after: List<String>): List<String> {
            val known = before.mapNotNull(::rightOf).toSet()
            return (before - after.toSet()) + (after - before.toSet()).filter { rightOf(it) in known }
        }
    }
}

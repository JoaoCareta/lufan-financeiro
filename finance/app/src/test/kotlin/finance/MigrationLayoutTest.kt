package finance

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.harness.RepoFiles
import finance.shared.adapters.persistence.SchemaModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Bean
import java.io.File

/**
 * Cada módulo numera as próprias migrações de 1 em diante, sem repetir e sem pular, e o nome segue
 * `V<n>__<contexto>_<o_que_muda>.sql` em inglês e snake_case. Duas branches que criam o mesmo número: a segunda renumera.
 */
@Tag("architecture")
class MigrationLayoutTest {
    @Test fun everyModuleNumbersItsMigrationsWithoutGapsOrRepeats() {
        assertEquals(emptyList<String>(), everyModuleNumbersItsMigrationsWithoutGapsOrRepeats(RepoFiles.migrationModules()))
    }

    @Test fun everyMigrationFolderIsRegistered() {
        // O `@Bean` de cada módulo, ligado por padrão ou não: a demonstração só sobe com `FINANCE_DEMO`. O que ele pede são
        // propriedades em texto, e aqui qualquer uma serve.
        val beans = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance").flatMap { it.methods }
            .filter { it.isAnnotatedWith(Bean::class.java) && it.rawReturnType.isEquivalentTo(SchemaModule::class.java) }
        val registered = beans.map { bean ->
            val properties = Array(bean.rawParameterTypes.size) { "ensaio" }
            bean.reflect().invoke(bean.owner.reflect().getDeclaredConstructor().newInstance(), *properties) as SchemaModule
        }
        assertEquals(emptyList<String>(), everyMigrationFolderIsRegistered(RepoFiles.migrationModules(), registered))
    }

    @Test fun theCollationCallbackIsTheOnlyFileOutsideTheModules() {
        assertEquals(emptyList<String>(), theCollationCallbackIsTheOnlyFileOutsideTheModules(RepoFiles.resources("db")))
    }

    companion object {
        private val name = Regex("""V([1-9]\d*)__[a-z][a-z0-9]*(?:_[a-z0-9]+)*\.sql""")

        /** Recebe as pastas dos módulos de migração. */
        fun everyModuleNumbersItsMigrationsWithoutGapsOrRepeats(modules: List<File>): List<String> = modules.flatMap { module ->
            val files = module.listFiles().orEmpty().map { it.name }.sorted()
            val versions = files.mapNotNull { name.matchEntire(it)?.groupValues?.get(1)?.toInt() }.sorted()
            files.filterNot(name::matches).map { "Nome fora do padrão em $module: $it" } +
                if (versions == (1..versions.size).toList()) emptyList() else listOf("Numeração de $module: $versions")
        }

        /** A pasta sem um [SchemaModule] não sobe: as migrações dela ficariam no repositório sem rodar. */
        fun everyMigrationFolderIsRegistered(folders: List<File>, registered: List<SchemaModule>): List<String> {
            val locations = registered.map { it.location }
            return folders.map { "${it.parentFile.name}/${it.name}" }.filter { it !in locations }.map { "$it sem SchemaModule" }
        }

        /** Recebe as pastas `db` de cada módulo: nelas só ficam as pastas dos módulos e um só callback, o da collation. */
        fun theCollationCallbackIsTheOnlyFileOutsideTheModules(dbs: List<File>): List<String> {
            val loose = dbs.flatMap { db -> db.listFiles().orEmpty().filter { it.isFile }.map { "Arquivo solto em $db: ${it.name}" } }
            val callback = dbs.flatMap { db -> db.resolve("callback").list().orEmpty().toList() }
            return loose + if (callback == listOf("beforeEachMigrate.sql")) emptyList() else listOf("Callbacks em $dbs: $callback")
        }
    }
}

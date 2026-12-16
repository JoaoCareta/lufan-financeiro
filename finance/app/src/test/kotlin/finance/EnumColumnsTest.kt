package finance

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AUDIT_DENIED
import finance.shared.kernel.Keyed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate

/**
 * Toda coluna `enum(...)` do banco aceita exatamente as chaves de um [Keyed] do código. Sem isso, a chave nova sem a migração dela
 * só apareceria na primeira gravação, como erro 500. A coluna é lida do banco migrado, depois de todo `alter table`.
 */
@SpringBootTest
class EnumColumnsTest @Autowired constructor(private val db: JdbcTemplate) {
    /** Colunas do Acesso que o SQL preenche com texto fixo, sem um enum no código. */
    private val literals = mapOf(
        "access_audit.result" to setOf(AUDIT_ALLOWED, AUDIT_DENIED),
        "removed_record.kind" to setOf("account", "profile"),
    )

    @Test fun everyEnumColumnHasTheKeysOfAnEnumOfTheCode() {
        val columns = db.queryForList(
            """select concat(table_name,'.',column_name,column_type) from information_schema.columns
                where table_schema=database() and data_type='enum'""",
            String::class.java,
        ).filterNotNull().associate { column ->
            column.substringBefore("enum(") to column.substringAfter("enum(").removeSuffix(")").split(',').map { it.trim('\'') }.toSet()
        }
        val enums = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")
            .filter { it.isEnum && it.isAssignableTo(Keyed::class.java) }
            .map { type -> type.reflect().enumConstants.map { (it as Keyed).key }.toSet() }
        assertEquals(setOf("customer", "supplier", "employee"), columns["party_role.role"])
        assertEquals(literals, columns.filterKeys { it in literals })
        val unmatched = (columns - literals.keys).filterValues { it !in enums }
        assertEquals(emptyMap<String, Set<String>>(), unmatched, "nenhum enum tem estas chaves: o valor novo leva a migração da coluna")
    }
}

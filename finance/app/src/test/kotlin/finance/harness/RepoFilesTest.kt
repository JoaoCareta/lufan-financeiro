package finance.harness

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

@Tag("unit")
class RepoFilesTest {
    @Test fun kotlinMainFindsTheApplication() {
        assertTrue(RepoFiles.kotlinMain().any { it.name == "Application.kt" })
    }

    @Test fun aModuleWithoutSourceFailsInsteadOfPassingEmpty(@TempDir root: File) {
        root.resolve("settings.gradle.kts").writeText("include(\":sample:one\", \":sample:two\")\n")
        root.resolve("sample/one/src/main/kotlin/One.kt").apply { parentFile.mkdirs() }.writeText("package finance.sample\n")
        assertEquals(listOf("sample/one", "sample/two"), RepoFiles.modules(root).map { it.relativeTo(root).invariantSeparatorsPath })
        assertThrows<IllegalStateException> { RepoFiles.kotlinMain(root) }
    }

    @Test fun resourceFindsASingleFolder() {
        assertTrue(RepoFiles.resource("db/platform").isDirectory)
    }

    @Test fun resourcesFailInsteadOfReturningNothing(@TempDir root: File) {
        root.resolve("settings.gradle.kts").writeText("include(\":sample:one\")\n")
        assertThrows<IllegalStateException> { RepoFiles.resources("db", root) }
    }

    @Test fun everyMigrationFolderIsAModuleExceptTheCallback(@TempDir root: File) {
        root.resolve("settings.gradle.kts").writeText("include(\":sample:one\")\n")
        val resources = root.resolve("sample/one/src/main/resources")
        resources.resolve("db/callback").mkdirs()
        assertThrows<IllegalStateException> { RepoFiles.migrationModules(root) }
        listOf("db/one", "seed/demo").forEach { resources.resolve(it).mkdirs() }
        assertEquals(listOf("one", "demo"), RepoFiles.migrationModules(root).map { it.name })
    }

    @Test fun aFrontWithoutSourcesFailsInsteadOfPassingEmpty(@TempDir root: File) {
        assertThrows<IllegalStateException> { RepoFiles.frontSources(root) }
        root.resolve("frontend/packages/app/src").mkdirs()
        assertThrows<IllegalStateException> { RepoFiles.frontSources(root) }
        root.resolve("frontend/packages/app/src/menu.ts").writeText("export {};\n")
        assertEquals(listOf("menu.ts"), RepoFiles.frontSources(root).map { it.name })
        assertThrows<IllegalStateException> { RepoFiles.frontStyles(root) }
        root.resolve("frontend/packages/app/src/base.css").writeText("a {}\n")
        assertEquals(listOf("base.css"), RepoFiles.frontStyles(root).map { it.name })
    }

    @Test fun migrationsComeInVersionOrder(@TempDir root: File) {
        root.resolve("settings.gradle.kts").writeText("")
        for (name in listOf("V10__sample_c.sql", "V2__sample_b.sql", "V1__sample_a.sql")) {
            root.resolve("src/main/resources/db/sample/$name").apply { parentFile.mkdirs() }.writeText("")
        }
        assertEquals(listOf("V1", "V2", "V10"), RepoFiles.migrations(root).map { it.name.substringBefore("__") })
    }

    @Test fun packageComesFromThePackageLine() {
        assertEquals("finance.harness", RepoFiles.packageOf(RepoFiles.kotlinTest().first { it.name == "RepoFiles.kt" }))
    }
}

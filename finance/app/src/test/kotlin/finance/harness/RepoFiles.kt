package finance.harness

import java.io.File

/**
 * Os arquivos do repositório que as regras do harness leem. Cada função reprova quando acharia zero arquivos: uma regra
 * que varre uma pasta vazia (caminho errado, módulo movido) passaria calada. A raiz vem de `finance.root`, que o Gradle passa.
 * O parâmetro `root` existe para o teste apontar um repositório de mentira.
 */
object RepoFiles {
    val root: File
        get() = File(checkNotNull(System.getProperty("finance.root")) { "Sem a propriedade finance.root: rode pelo Gradle" })

    /** As pastas dos módulos do `settings.gradle.kts` (`:platform:access` vira `platform/access`); sem `include`, só a raiz. */
    fun modules(root: File = this.root): List<File> {
        val settings = root.resolve("settings.gradle.kts").readText()
        val paths = Regex("""include\(([^)]*)\)""").findAll(settings)
            .flatMap { Regex("\"([^\"]+)\"").findAll(it.groupValues[1]) }
            .map { root.resolve(it.groupValues[1].trim(':').replace(':', '/')) }
            .toList()
        return paths.ifEmpty { listOf(root) }
    }

    /** Todo módulo fora de `tools/` tem código Kotlin; um sem nenhum `.kt` é caminho errado, nunca módulo vazio. */
    fun kotlinMain(root: File = this.root): List<File> = modules(root).flatMap { module ->
        val files = kotlinFiles(module.resolve("src/main/kotlin"))
        val tool = module.relativeTo(root).invariantSeparatorsPath.startsWith("tools/")
        check(files.isNotEmpty() || tool) { "Módulo sem .kt em src/main/kotlin: $module" }
        files
    }.also { check(it.isNotEmpty()) { "Nenhum .kt em src/main/kotlin" } }

    fun kotlinTest(root: File = this.root): List<File> = modules(root).flatMap { kotlinFiles(it.resolve("src/test/kotlin")) }
        .also { check(it.isNotEmpty()) { "Nenhum .kt em src/test/kotlin" } }

    /** O caminho dentro de `src/main/resources` de exatamente um módulo. */
    fun resource(path: String, root: File = this.root): File {
        val found = resourcesOf(path, root)
        check(found.size == 1) { "$path deveria estar em um só src/main/resources; achei ${found.size}: $found" }
        return found.single()
    }

    /** O caminho dentro de `src/main/resources` de cada módulo que o tem (`db` fica dividido entre os donos). */
    fun resources(path: String, root: File = this.root): List<File> =
        resourcesOf(path, root).also { check(it.isNotEmpty()) { "$path em nenhum src/main/resources" } }

    /** As pastas de migração: cada subpasta de `db` e de `seed` é um módulo do banco, menos a do callback. */
    fun migrationModules(root: File = this.root): List<File> = (resources("db", root) + resourcesOf("seed", root))
        .flatMap { it.listFiles().orEmpty().filter { module -> module.isDirectory && module.name != "callback" } }
        .also { check(it.isNotEmpty()) { "Nenhuma pasta de migração em db" } }

    /** As migrações de `db/` de todos os módulos, na ordem das versões: o que uma muda vale sobre as anteriores. */
    fun migrations(root: File = this.root): List<File> = resources("db", root)
        .flatMap { db -> db.walk().filter { it.extension == "sql" } }
        .sortedBy { it.name.substringAfter('V').substringBefore("__").toIntOrNull() ?: 0 }

    /** O TypeScript de `frontend/packages`. */
    fun frontSources(root: File = this.root): List<File> =
        root.resolve("frontend/packages").walk().filter { it.isFile && it.extension in setOf("ts", "tsx") }.toList()
            .also { check(it.isNotEmpty()) { "Nenhum .ts em frontend/packages" } }

    /** As folhas de estilo de `frontend/packages`. */
    fun frontStyles(root: File = this.root): List<File> =
        root.resolve("frontend/packages").walk().filter { it.isFile && it.extension == "css" }.toList()
            .also { check(it.isNotEmpty()) { "Nenhum .css em frontend/packages" } }

    private fun resourcesOf(path: String, root: File) = modules(root).map { it.resolve("src/main/resources/$path") }.filter { it.exists() }

    fun doc(path: String): File = root.resolve("docs/$path").also { check(it.exists()) { "Documento ausente: $it" } }

    fun packageOf(file: File): String = checkNotNull(file.useLines { lines -> lines.firstOrNull { it.startsWith("package ") } }) {
        "Sem linha package: $file"
    }.removePrefix("package ").trim()

    private fun kotlinFiles(dir: File) = dir.walk().filter { it.isFile && it.extension == "kt" }.toList()
}

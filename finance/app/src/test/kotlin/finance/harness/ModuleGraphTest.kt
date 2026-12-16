package finance.harness

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File

/**
 * As regras do grafo de módulos. As dependências vêm dos `project(":…")` do `build.gradle.kts` de cada módulo do settings; o
 * uso vem dos `import finance.*` do código do módulo. `tools/` não é código do produto e fica fora delas.
 */
@Tag("architecture")
class ModuleGraphTest {
    private val graph = graph(RepoFiles.root)

    @Test fun platformNeverDependsOnFinance() = assertEquals(emptyList<String>(), platformNeverDependsOnFinance(graph))

    @Test fun contextsMeetOnlyThroughTheirApi() = assertEquals(emptyList<String>(), contextsMeetOnlyThroughTheirApi(graph))

    @Test fun apiModulesStayPlain() = assertEquals(emptyList<String>(), apiModulesStayPlain(graph))

    @Test fun onlyTheAppDependsOnImplementations() = assertEquals(emptyList<String>(), onlyTheAppDependsOnImplementations(graph))

    @Test fun declaredDependenciesAreTheImportedOnes() = assertEquals(emptyList<String>(), declaredDependenciesAreTheImportedOnes(graph))

    @Test fun everyModuleHoldsCodeOfItsOwnPackages() = assertEquals(emptyList<String>(), everyModuleHoldsCodeOfItsOwnPackages(graph))

    @Test fun contractsAndFilesStaySmall() = assertEquals(emptyList<String>(), contractsAndFilesStaySmall(graph))

    /** Um projeto Gradle: `path` como `:platform:access`, a pasta e os projetos que o `build.gradle.kts` dele declara. */
    data class Module(val path: String, val dir: File, val dependencies: Set<String>) {
        val tool get() = path.startsWith(":tools:")
        val api get() = path.endsWith("-api")
        val platformBase get() = path in PLATFORM
        val implementation get() = !tool && !api && !platformBase && path != APP
    }

    companion object {
        const val APP = ":finance:app"

        /** kernel, persistence e web: a "plataforma" que todo módulo pode usar. */
        val PLATFORM = setOf(":platform:kernel", ":platform:persistence", ":platform:web")
        private val projectDependency = Regex("""project\("(:[^"]+)"\)""")
        private val import = Regex("""^import (finance\.[\w.]+)""", RegexOption.MULTILINE)

        fun graph(root: File): List<Module> = RepoFiles.modules(root).map { dir ->
            val path = ":" + dir.relativeTo(root).invariantSeparatorsPath.replace('/', ':')
            val build = dir.resolve("build.gradle.kts")
            check(build.isFile) { "Módulo sem build.gradle.kts: $dir" }
            Module(path, dir, projectDependency.findAll(build.readText()).map { it.groupValues[1] }.toSet())
        }

        /** A plataforma serve a qualquer sistema: não conhece o Financeiro. */
        fun platformNeverDependsOnFinance(graph: List<Module>): List<String> = graph.filter { it.path.startsWith(":platform:") }
            .flatMap { module -> module.dependencies.filter { it.startsWith(":finance:") }.map { "${module.path} depende de $it" } }

        /** Fora a plataforma, um módulo de implementação só alcança outro contexto pelo `-api` dele. */
        fun contextsMeetOnlyThroughTheirApi(graph: List<Module>): List<String> = graph.filter(Module::implementation)
            .flatMap { module ->
                module.dependencies.filterNot { it.endsWith("-api") || it in PLATFORM }.map { "${module.path} depende de $it" }
            }

        /** Um `-api` depende só do kernel e de outros `-api`, e não conhece o Spring. */
        fun apiModulesStayPlain(graph: List<Module>): List<String> = graph.filter(Module::api).flatMap { module ->
            val build = module.dir.resolve("build.gradle.kts").readText()
            val spring = "finance.spring" in build || "finance.app" in build
            val springImports = sources(module).filter { "import org.springframework" in it.readText() }
            module.dependencies.filterNot { it.endsWith("-api") || it == ":platform:kernel" }.map { "${module.path} depende de $it" } +
                listOfNotNull("${module.path} aplica Spring no build".takeIf { spring }) +
                springImports.map { "${module.path} importa Spring em ${it.name}" }
        }

        /** Só a aplicação junta as implementações; os outros módulos se falam pelo `-api`. */
        fun onlyTheAppDependsOnImplementations(graph: List<Module>): List<String> {
            val implementations = graph.filter(Module::implementation).map(Module::path).toSet()
            return graph.filter { it.path != APP }.flatMap { module ->
                module.dependencies.filter { it in implementations }.map { "${module.path} depende da implementação $it" }
            }
        }

        /**
         * Os módulos dos `import finance.*` (main e test) são exatamente os declarados; nem sobra, nem falta. O `finance:app`
         * junta todo módulo de implementação, mesmo o que nenhum código dele importa: fora dele, o Spring não acharia os beans
         * e as regras do `BoundariesTest`, que leem as classes da aplicação, não veriam o contexto.
         */
        fun declaredDependenciesAreTheImportedOnes(graph: List<Module>): List<String> {
            val owners = graph.filterNot(Module::tool)
            val assembled = owners.filter(Module::implementation).map(Module::path).toSet()
            return owners.flatMap { module ->
                val used = sources(module).flatMap { file -> import.findAll(file.readText()).map { it.groupValues[1] } }
                    .map { ownerOf(it, owners) }.toSet() - module.path
                val declared = module.dependencies.filterNot { it.startsWith(":tools:") }.toSet()
                val joined = if (module.path == APP) assembled else emptySet()
                (used - declared).map { "${module.path} importa $it sem declarar" } +
                    (declared - used - joined).map { "${module.path} declara $it sem importar" } +
                    (joined - declared - used).map { "${module.path} não junta $it" }
            }
        }

        /** Todo módulo tem código Kotlin, e só dos pacotes dele; o `finance:app` guarda o que ainda não tem módulo. */
        fun everyModuleHoldsCodeOfItsOwnPackages(graph: List<Module>): List<String> {
            val owners = graph.filterNot(Module::tool)
            return owners.flatMap { module ->
                val files = kotlinFiles(module.dir.resolve("src/main/kotlin"))
                if (files.isEmpty()) return@flatMap listOf("${module.path} sem código em src/main/kotlin")
                files.map { it to RepoFiles.packageOf(it) }.filter { (_, pkg) -> ownerOf(pkg, owners) != module.path }
                    .map { (file, pkg) -> "${module.path} guarda $pkg (${file.name}), que é de ${ownerOf(pkg, owners)}" }
            }
        }

        /** Linhas de código, sem brancos nem comentários: um contrato ou arquivo maior que isso pede divisão. */
        const val NCLOC_MAX = 250

        /**
         * Um contrato largo acopla quem o usa a tudo o que ele publica, e um arquivo longo junta regras que mudam por motivos
         * diferentes. Reprova o módulo `-api` e o arquivo Kotlin de produção acima de [NCLOC_MAX] linhas, contadas sem as
         * em branco e sem os comentários.
         */
        fun contractsAndFilesStaySmall(graph: List<Module>): List<String> = graph.filterNot(Module::tool).flatMap { module ->
            val files = kotlinFiles(module.dir.resolve("src/main/kotlin")).map { it to ncloc(it.readText()) }
            val contract = files.sumOf { it.second }.takeIf { module.api && it > NCLOC_MAX }?.let { "${module.path} tem $it linhas" }
            listOfNotNull(contract) + files.filter { it.second > NCLOC_MAX }.map { (file, lines) -> "${file.name} tem $lines linhas" }
        }

        /** Comentário de bloco vira linhas vazias, e linha em branco ou de `//` não conta. */
        fun ncloc(text: String): Int = Regex("""/\*[\s\S]*?\*/""").replace(text) { match -> "\n".repeat(match.value.count { it == '\n' }) }
            .lines().count { it.isNotBlank() && !it.trimStart().startsWith("//") }

        /** O pacote raiz de cada módulo; `null` para o `finance:app`, dono de tudo que nenhum outro módulo tem. */
        fun packageOf(path: String): String? = when (path) {
            APP -> null
            ":platform:kernel" -> "finance.shared.kernel"
            ":platform:persistence" -> "finance.shared.adapters.persistence"
            ":platform:web" -> "finance.shared.web"
            else -> path.substringAfterLast(':').let {
                if (it.endsWith("-api")) "finance.${it.removeSuffix("-api")}.api" else "finance.$it"
            }
        }

        /** O módulo do pacote mais longo que prefixa o nome; sem nenhum, o `finance:app`. */
        private fun ownerOf(name: String, graph: List<Module>): String = graph
            .mapNotNull { module -> packageOf(module.path)?.takeIf { name == it || name.startsWith("$it.") }?.let { it to module.path } }
            .maxByOrNull { it.first.length }?.second ?: APP

        private fun sources(module: Module) = listOf("src/main/kotlin", "src/test/kotlin").flatMap { kotlinFiles(module.dir.resolve(it)) }

        private fun kotlinFiles(dir: File) = dir.walk().filter { it.isFile && it.extension == "kt" }.toList()
    }
}

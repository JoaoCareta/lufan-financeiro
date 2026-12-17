import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Todo módulo Kotlin: alvo 21, estilo, tamanho, cobertura, lock de dependências, suítes por tag e mutação.
plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
    jacoco
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
    id("info.solidsoft.pitest")
}

repositories { mavenCentral() }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
java { targetCompatibility = JavaVersion.VERSION_21 }
// Sem isto, um JDK mais novo que o alvo recusa compilar Java (fonte 25, alvo 21).
tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
// Módulo sem `gradle.lockfile`, ou com dependência fora dele, não compila: regrave-o com `dependencies --write-locks`.
dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}
base.archivesName.set("finance-" + project.name)

val libs = the<VersionCatalogsExtension>().named("libs")
dependencies {
    // Todo módulo testa com o JUnit; nos módulos com Spring, o BOM do Spring Boot fixa a mesma versão.
    "testImplementation"(platform(libs.findLibrary("junit-bom").get()))
    "testImplementation"("org.junit.jupiter:junit-jupiter")
    "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    // Filtro do Pitest para a checagem de nulo que o compilador Kotlin insere em retornos de código Java.
    "pitest"(project(":tools:mutation-filter"))
}

val testSuite = providers.gradleProperty("testSuite").getOrElse("all")
tasks.test {
    // Os testes do harness leem os arquivos do repositório a partir daqui.
    systemProperty("finance.root", rootDir.path)
    // Gradle 9: sem isto, um módulo com testes mas nenhum da suíte pedida reprova o build. Quem garante que algum
    // teste rodou é o scripts/check_test_results.py.
    failOnNoDiscoveredTests.set(false)
    // O padrão do Gradle mostra só a classe do erro e a linha: a mensagem da regra, que diz o que consertar, ficaria no relatório.
    testLogging.exceptionFormat = TestExceptionFormat.FULL
    useJUnitPlatform {
        when (testSuite) {
            "unit" -> includeTags("unit")
            "architecture" -> includeTags("architecture")
            // Os retratos leem o banco recém-semeado: rodam sozinhos, antes de quem grava.
            "portrait" -> includeTags("portrait")
            "integration" -> excludeTags("unit", "architecture", "portrait")
            "all" -> excludeTags("portrait")
            else -> error("Unknown test suite: $testSuite")
        }
    }
}
jacoco { toolVersion = "0.8.14" }
ktlint { version.set("1.7.1") }
// Mutação noturna sobre o domínio, com os testes unitários (workflow mutation.yml).
pitest {
    pitestVersion.set("1.30.2")
    junit5PluginVersion.set("1.2.3")
    // -PpitTargets e -PpitTests (lista separada por vírgula) restringem a mutação a um pedaço.
    fun listProperty(name: String, default: List<String>) =
        providers.gradleProperty(name).map { it.split(",").map(String::trim).filter(String::isNotEmpty) }.orElse(default)
    targetClasses.set(listProperty("pitTargets", listOf("finance.*.domain.*", "finance.shared.kernel.*")))
    targetTests.set(listProperty("pitTests", listOf("finance.*")))
    includedGroups.set(listOf("unit"))
    threads.set(Runtime.getRuntime().availableProcessors())
    outputFormats.set(listOf("HTML", "XML"))
    timestampedReports.set(false)
    // Módulo sem domínio nem kernel (persistence, web, -api) não tem o que mutar e não reprova por isso.
    failWhenNoMutations.set(false)
    mutationThreshold.set(providers.gradleProperty("mutationThreshold").map(String::toInt).orElse(0))
}
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootDir.resolve("detekt.yml"))
    source.setFrom("src/main/kotlin")
}
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    // A suíte de integração soma as execuções das suítes unitária e de arquitetura de todos os módulos, que o CI
    // traz de outros jobs para reports/unit e reports/architecture.
    if (testSuite == "integration") {
        executionData(fileTree(rootDir.resolve("reports")) { include("unit/**/*.exec", "architecture/**/*.exec") })
    }
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
tasks.withType<dev.detekt.gradle.Detekt>().configureEach { jvmTarget = "21" }
// Fora do domínio, o método só carrega, chama a regra e grava, e o adaptador só converte. Uma segunda passada
// do detekt, com o detekt-layers.yml, olha só application e adapters; o domínio segue o detekt.yml.
val detektLayers = tasks.register<dev.detekt.gradle.Detekt>("detektLayers") {
    description = "Complexidade baixa em application e adapters."
    config.setFrom(rootDir.resolve("detekt-layers.yml"))
    buildUponDefaultConfig = false
    setSource(files("src/main/kotlin"))
    include("**/application/**", "**/adapters/**")
}
tasks.named("detekt") { dependsOn(detektLayers) }

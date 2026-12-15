// O filtro de mutantes equivalentes do Pitest, em Java, ligado à configuração `pitest` pelo finance.kotlin.
plugins { `java-library` }

repositories { mavenCentral() }
// Sem isto, um JDK mais novo que o alvo recusa compilar (fonte 25, alvo 21).
tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
dependencyLocking { lockAllConfigurations() }

dependencies { compileOnly(libs.pitest.entry) }

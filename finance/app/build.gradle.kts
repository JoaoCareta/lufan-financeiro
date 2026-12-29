// A aplicação: junta os módulos, sobe o Spring e guarda os testes que olham o sistema inteiro.
plugins { id("finance.app") }

dependencies {
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:web"))
    implementation(project(":platform:access-api"))
    implementation(project(":platform:access"))
    implementation(project(":finance:parties-api"))
    implementation(project(":finance:parties"))
    implementation(project(":finance:chart-api"))
    implementation(project(":finance:chart"))
    implementation(project(":finance:treasury-api"))
    implementation(project(":finance:treasury"))
    implementation(project(":finance:titles-api"))
    implementation(project(":finance:titles"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation(kotlin("reflect"))
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-mysql")
    runtimeOnly("org.mariadb.jdbc:mariadb-java-client")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation(libs.archunit)
}

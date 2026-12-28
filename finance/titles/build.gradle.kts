// Títulos: as contas a pagar e a receber de cada empresa, com as parcelas, a classificação e o cancelamento.
plugins { id("finance.spring") }

dependencies {
    api(project(":finance:titles-api"))
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:access-api"))
    implementation(project(":finance:parties-api"))
    implementation(project(":finance:chart-api"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
}

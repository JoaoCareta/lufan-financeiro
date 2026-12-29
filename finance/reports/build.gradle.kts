// Gestão: os relatórios de cada empresa, só de leitura, calculados a partir do que os títulos, a tesouraria e o plano de contas publicam.
plugins { id("finance.spring") }

dependencies {
    implementation(project(":platform:kernel"))
    implementation(project(":platform:access-api"))
    implementation(project(":finance:chart-api"))
    implementation(project(":finance:parties-api"))
    implementation(project(":finance:titles-api"))
    implementation(project(":finance:treasury-api"))
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
}

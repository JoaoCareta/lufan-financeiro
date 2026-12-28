// Plano de contas: os grupos e as contas em que cada empresa classifica as receitas e as despesas.
plugins { id("finance.spring") }

dependencies {
    api(project(":finance:chart-api"))
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:access-api"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
}

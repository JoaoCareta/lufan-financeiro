// O Acesso: contas, perfis, permissões por empresa e auditoria.
plugins { id("finance.spring") }

dependencies {
    api(project(":platform:access-api"))
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:web"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("tools.jackson.module:jackson-module-kotlin")
}

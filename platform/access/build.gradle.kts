// O Acesso: contas, perfis, permissões por empresa e auditoria.
plugins { id("finance.spring") }

dependencies {
    api(project(":platform:access-api"))
    implementation(project(":platform:kernel"))
    testImplementation(project(":platform:web"))
    testImplementation("tools.jackson.module:jackson-module-kotlin")
}

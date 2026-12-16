// Parceiros: clientes, fornecedores e colaboradores de cada empresa, num cadastro só.
plugins { id("finance.spring") }

dependencies {
    api(project(":finance:parties-api"))
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:web"))
    implementation(project(":platform:access-api"))
}

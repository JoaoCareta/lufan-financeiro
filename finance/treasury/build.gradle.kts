// Tesouraria: as contas financeiras de cada empresa, os lançamentos do caixa, as transferências e o extrato.
plugins { id("finance.spring") }

dependencies {
    api(project(":finance:treasury-api"))
    implementation(project(":platform:kernel"))
    implementation(project(":platform:persistence"))
    implementation(project(":platform:web"))
    implementation(project(":platform:access-api"))
}

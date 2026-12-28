// O contrato de Títulos que os outros contextos usam: o título, a natureza dele, as somas dos relatórios e o aviso de que ele mudou. Sem Spring.
plugins { id("finance.kotlin") }

dependencies {
    api(project(":platform:kernel"))
    api(project(":finance:chart-api"))
    api(project(":finance:parties-api"))
}

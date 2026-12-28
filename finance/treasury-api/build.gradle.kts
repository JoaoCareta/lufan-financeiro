// O contrato da Tesouraria que os outros contextos usam: a conta financeira, o caixa que eles movimentam e o aviso de que ele mudou. Sem Spring.
plugins { id("finance.kotlin") }

dependencies {
    api(project(":platform:kernel"))
}

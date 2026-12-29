// Cada módulo aplica um plugin de convenção de build-logic (finance.kotlin, finance.spring, finance.app); a raiz não tem build.gradle.kts.
pluginManagement { includeBuild("build-logic") }
rootProject.name = "lufan-financeiro"
include(":platform:kernel")
include(":platform:persistence")
include(":platform:web")
include(":platform:access-api")
include(":platform:access")
include(":finance:parties-api")
include(":finance:parties")
include(":finance:chart-api")
include(":finance:chart")
include(":finance:treasury-api")
include(":finance:treasury")
include(":finance:titles-api")
include(":finance:titles")
include(":finance:reports")
include(":finance:app")
include(":tools:mutation-filter")

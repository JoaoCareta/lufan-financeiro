# Catálogo de versões

As versões que este repositório usa, para que servem e onde está o manual de cada uma. `python scripts/catalog.py` confere cada linha contra o arquivo da coluna Origem e reprova a dependência que falta aqui.

As bibliotecas são fixadas nos arquivos de lock (`gradle.lockfile` de cada módulo e `frontend/package-lock.json`); os pacotes do Python, nas listas com hash de `scripts/`; as imagens do `compose.yaml` e a distribuição do Gradle, pelo digest. Para subir uma versão, mude a origem, refaça o lock e atualize a linha no mesmo PR.

## Back-end

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| Kotlin | 2.3.20 | A linguagem do back-end, com alvo Java 21 | gradle/libs.versions.toml | [API](https://kotlinlang.org/docs/home.html) | [Release](https://github.com/JetBrains/kotlin/releases/tag/v2.3.20) |
| org.springframework.boot:spring-boot-dependencies | 4.0.11 | As versões das bibliotecas do Spring e das que ele traz | gradle.lockfile | [API](https://docs.spring.io/spring-boot/4.0/) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| org.springframework.boot:spring-boot-starter-webmvc | 4.0.11 | Rotas HTTP | gradle.lockfile | [API](https://docs.spring.io/spring-boot/4.0/reference/web/) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| org.springframework.boot:spring-boot-starter-jdbc | 4.0.11 | Consultas e transações | gradle.lockfile | [API](https://docs.spring.io/spring-boot/4.0/reference/data/sql.html) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| org.springframework:spring-tx | 7.0.12 | A transação de leitura dos relatórios, que não acessam o banco por conta própria | gradle.lockfile | [API](https://docs.spring.io/spring-framework/reference/data-access/transaction.html) | [Release](https://github.com/spring-projects/spring-framework/releases/tag/v7.0.12) |
| org.springframework.boot:spring-boot-starter-flyway | 4.0.11 | Migrações do banco na subida da API | gradle.lockfile | [API](https://docs.spring.io/spring-boot/4.0/how-to/data-initialization.html) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| org.springframework.boot:spring-boot-starter-security-oauth2-resource-server | 4.0.11 | Conferência do token do login | gradle.lockfile | [API](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| tools.jackson.module:jackson-module-kotlin | 3.1.9 | JSON das classes Kotlin | gradle.lockfile | [API](https://github.com/FasterXML/jackson-module-kotlin) | [Release](https://github.com/FasterXML/jackson-module-kotlin/tree/jackson-module-kotlin-3.1.9) |
| org.flywaydb:flyway-mysql | 11.14.1 | O Flyway no MariaDB | gradle.lockfile | [API](https://documentation.red-gate.com/flyway/reference/database-driver-reference/mariadb) | [Release](https://github.com/flyway/flyway/releases/tag/flyway-11.14.1) |
| org.mariadb.jdbc:mariadb-java-client | 3.5.11 | Conexão com o MariaDB | gradle.lockfile | [API](https://mariadb.com/docs/connectors/mariadb-connector-j/about-mariadb-connector-j) | [Release](https://github.com/mariadb-corporation/mariadb-connector-j/releases/tag/3.5.11) |

## Testes e qualidade do back-end

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| org.junit:junit-bom | 6.0.3 | A versão do JUnit nos módulos sem Spring | gradle.lockfile | [API](https://docs.junit.org/6.0.3/) | [Release](https://github.com/junit-team/junit-framework/releases/tag/r6.0.3) |
| org.junit.jupiter:junit-jupiter | 6.0.3 | Os testes de todo módulo | gradle.lockfile | [API](https://docs.junit.org/6.0.3/) | [Release](https://github.com/junit-team/junit-framework/releases/tag/r6.0.3) |
| org.junit.platform:junit-platform-launcher | 6.0.3 | Liga o JUnit ao Gradle | gradle.lockfile | [API](https://docs.junit.org/6.0.3/) | [Release](https://github.com/junit-team/junit-framework/releases/tag/r6.0.3) |
| org.springframework.boot:spring-boot-starter-webmvc-test | 4.0.11 | Testes das rotas | gradle.lockfile | [API](https://docs.spring.io/spring-boot/4.0/reference/testing/) | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.0.11) |
| org.springframework.security:spring-security-test | 7.0.10 | Token de mentira nos testes das rotas | gradle.lockfile | [API](https://docs.spring.io/spring-security/reference/servlet/test/) | [Release](https://github.com/spring-projects/spring-security/releases/tag/7.0.10) |
| com.tngtech.archunit:archunit | 1.4.1 | Regras de arquitetura sobre as classes compiladas | gradle.lockfile | [API](https://www.archunit.org/userguide/html/000_Index.html) | [Release](https://github.com/TNG/ArchUnit/releases/tag/v1.4.1) |
| org.jacoco:org.jacoco.agent | 0.8.14 | Cobertura dos testes | gradle.lockfile | [API](https://www.jacoco.org/jacoco/trunk/doc/) | [Release](https://github.com/jacoco/jacoco/releases/tag/v0.8.14) |
| org.jlleitschuh.gradle.ktlint (plugin do Gradle) | 13.1.0 | Roda o ktlint em cada módulo | gradle/libs.versions.toml | [API](https://github.com/JLLeitschuh/ktlint-gradle#readme) | [Release](https://github.com/JLLeitschuh/ktlint-gradle/releases/tag/v13.1.0) |
| com.pinterest.ktlint:ktlint-cli | 1.7.1 | Estilo do Kotlin, com o `.editorconfig` | gradle.lockfile | [API](https://ktlint.github.io/ktlint/1.7.1/) | [Release](https://github.com/ktlint/ktlint/releases/tag/1.7.1) |
| dev.detekt (plugin do Gradle) | 2.0.0-alpha.7 | Tamanho, complexidade e número solto; a linha 1.x não roda no JDK 25 | gradle/libs.versions.toml | [API](https://detekt.dev/docs/intro) | [Release](https://github.com/detekt/detekt/releases/tag/v2.0.0-alpha.7) |
| info.solidsoft.pitest (plugin do Gradle) | 1.19.0 | Roda o Pitest em cada módulo | gradle/libs.versions.toml | [API](https://gradle-pitest-plugin.solidsoft.info/) | [Release](https://plugins.gradle.org/plugin/info.solidsoft.pitest/1.19.0) |
| org.pitest:pitest | 1.30.2 | Mutação do domínio ([0006](adr/0006-piso-de-mutacao.md)) | build-logic/src/main/kotlin/finance.kotlin.gradle.kts | [API](https://pitest.org/quickstart/) | [Release](https://github.com/hcoles/pitest/releases/tag/1.30.2) |
| org.pitest:pitest-entry | 1.30.2 | A interface que o filtro de `tools/mutation-filter` implementa | gradle.lockfile | [API](https://pitest.org/quickstart/advanced/) | [Release](https://github.com/hcoles/pitest/releases/tag/1.30.2) |

## Front

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| react | 19.2.4 | As telas | frontend/package-lock.json | [API](https://react.dev/reference/react) | [Release](https://www.npmjs.com/package/react/v/19.2.4) |
| react-dom | 19.2.4 | O React no navegador | frontend/package-lock.json | [API](https://react.dev/reference/react-dom) | [Release](https://www.npmjs.com/package/react-dom/v/19.2.4) |
| keycloak-js | 26.2.0 | O login no Keycloak | frontend/package-lock.json | [API](https://www.keycloak.org/securing-apps/javascript-adapter) | [Release](https://www.npmjs.com/package/keycloak-js/v/26.2.0) |
| typescript | 5.9.3 | A linguagem do front | frontend/package-lock.json | [API](https://www.typescriptlang.org/docs/) | [Release](https://www.npmjs.com/package/typescript/v/5.9.3) |
| vite | 8.3.8 | Compila a página | frontend/package-lock.json | [API](https://vite.dev/guide/) | [Release](https://www.npmjs.com/package/vite/v/8.3.8) |
| openapi-typescript | 7.13.0 | Gera os tipos da tela a partir do `docs/openapi.json` | frontend/package-lock.json | [API](https://openapi-ts.dev/introduction) | [Release](https://www.npmjs.com/package/openapi-typescript/v/7.13.0) |
| @types/react | 19.2.14 | Tipos do React | frontend/package-lock.json | [API](https://github.com/DefinitelyTyped/DefinitelyTyped/tree/master/types/react) | [Release](https://www.npmjs.com/package/@types/react/v/19.2.14) |
| @types/react-dom | 19.2.3 | Tipos do React no navegador | frontend/package-lock.json | [API](https://github.com/DefinitelyTyped/DefinitelyTyped/tree/master/types/react-dom) | [Release](https://www.npmjs.com/package/@types/react-dom/v/19.2.3) |
| @types/node | 24.19.4 | Tipos do Node nos testes e nas jornadas | frontend/package-lock.json | [API](https://github.com/DefinitelyTyped/DefinitelyTyped/tree/master/types/node) | [Release](https://www.npmjs.com/package/@types/node/v/24.19.4) |

## Testes e qualidade do front

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| vitest | 5.1.2 | Os testes das telas e das regras do front | frontend/package-lock.json | [API](https://vitest.dev/guide/) | [Release](https://www.npmjs.com/package/vitest/v/5.1.2) |
| @vitest/coverage-v8 | 5.1.2 | Cobertura do Vitest | frontend/package-lock.json | [API](https://vitest.dev/guide/coverage) | [Release](https://www.npmjs.com/package/@vitest/coverage-v8/v/5.1.2) |
| jsdom | 29.1.1 | O navegador simulado do Vitest | frontend/package-lock.json | [API](https://github.com/jsdom/jsdom) | [Release](https://www.npmjs.com/package/jsdom/v/29.1.1) |
| @testing-library/react | 16.3.2 | Testa a tela pelo que a pessoa vê | frontend/package-lock.json | [API](https://testing-library.com/docs/react-testing-library/intro/) | [Release](https://www.npmjs.com/package/@testing-library/react/v/16.3.2) |
| @playwright/test | 1.60.0 | As jornadas no navegador de verdade | frontend/package-lock.json | [API](https://playwright.dev/docs/intro) | [Release](https://www.npmjs.com/package/@playwright/test/v/1.60.0) |
| @stryker-mutator/core | 10.1.1 | Mutação do front ([0006](adr/0006-piso-de-mutacao.md)) | frontend/package-lock.json | [API](https://stryker-mutator.io/docs/stryker-js/introduction/) | [Release](https://www.npmjs.com/package/@stryker-mutator/core/v/10.1.1) |
| @stryker-mutator/vitest-runner | 10.1.1 | O Vitest dentro do Stryker | frontend/package-lock.json | [API](https://stryker-mutator.io/docs/stryker-js/vitest-runner/) | [Release](https://www.npmjs.com/package/@stryker-mutator/vitest-runner/v/10.1.1) |
| eslint | 10.15.0 | Regras de código | frontend/package-lock.json | [API](https://eslint.org/docs/latest/) | [Release](https://www.npmjs.com/package/eslint/v/10.15.0) |
| @eslint/js | 10.0.1 | As regras recomendadas do ESLint | frontend/package-lock.json | [API](https://eslint.org/docs/latest/use/configure/) | [Release](https://www.npmjs.com/package/@eslint/js/v/10.0.1) |
| typescript-eslint | 8.72.2 | As regras que dependem dos tipos | frontend/package-lock.json | [API](https://typescript-eslint.io/getting-started) | [Release](https://www.npmjs.com/package/typescript-eslint/v/8.72.2) |
| eslint-plugin-react-hooks | 7.1.1 | As regras dos hooks do React | frontend/package-lock.json | [API](https://react.dev/reference/eslint-plugin-react-hooks) | [Release](https://www.npmjs.com/package/eslint-plugin-react-hooks/v/7.1.1) |
| eslint-plugin-sonarjs | 4.2.3 | As regras do SonarCloud, antes do push | frontend/package-lock.json | [API](https://github.com/SonarSource/SonarJS/blob/master/packages/analysis/src/jsts/rules/README.md) | [Release](https://www.npmjs.com/package/eslint-plugin-sonarjs/v/4.2.3) |
| globals | 17.14.0 | Os nomes globais que o ESLint aceita | frontend/package-lock.json | [API](https://github.com/sindresorhus/globals) | [Release](https://www.npmjs.com/package/globals/v/17.14.0) |
| prettier | 3.10.1 | Formatação do front | frontend/package-lock.json | [API](https://prettier.io/docs/) | [Release](https://www.npmjs.com/package/prettier/v/3.10.1) |

## Ambiente

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| Gradle | 9.1.0 | Compila e testa o back-end | gradle/wrapper/gradle-wrapper.properties | [API](https://docs.gradle.org/9.1.0/userguide/userguide.html) | [Release](https://docs.gradle.org/9.1.0/release-notes.html) |
| Eclipse Temurin | 25-jre | O Java que roda a API | compose.yaml | [API](https://docs.oracle.com/en/java/javase/25/) | [Release](https://hub.docker.com/_/eclipse-temurin) |
| MariaDB | 11.8.10 | O banco | compose.yaml | [API](https://mariadb.com/docs/server) | [Release](https://mariadb.com/docs/release-notes/community-server/11.8/11.8.10) |
| Keycloak | 26.6.1 | O login e o diretório de pessoas | compose.yaml | [API](https://www.keycloak.org/documentation) | [Release](https://github.com/keycloak/keycloak/releases/tag/26.6.1) |
| nginx | 1.28-alpine | Entrega a página e repassa a API e o login | compose.yaml | [API](https://nginx.org/en/docs/) | [Release](https://hub.docker.com/_/nginx) |
| Node.js | 24.12.0 | Compila e testa o front | .github/workflows/verify.yml | [API](https://nodejs.org/docs/latest-v24.x/api/) | [Release](https://nodejs.org/en/blog/release/v24.12.0) |

## Scripts

| Componente | Versão | Para que serve | Origem | Manual | Versão publicada |
|---|---|---|---|---|---|
| ruff | 0.17.6 | Regras de código do Python (`ruff.toml`) | scripts/lint-requirements.txt | [API](https://docs.astral.sh/ruff/) | [Release](https://pypi.org/project/ruff/0.17.6/) |
| PyMySQL | 1.1.2 | Compara o banco atualizado com o instalado do zero | scripts/migration-requirements.txt | [API](https://pymysql.readthedocs.io/en/latest/) | [Release](https://pypi.org/project/PyMySQL/1.1.2/) |
| anthropic | 2.17.0 | A revisão por IA do PR (`scripts/ai_review.py`) | scripts/review-requirements.txt | [API](https://platform.claude.com/docs/en/api/sdks/python) | [Release](https://pypi.org/project/anthropic/2.17.0/) |

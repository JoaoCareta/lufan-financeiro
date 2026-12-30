# A verificação, por estágio. O que cada um confere é o que o CI confere (.github/workflows/verify.yml):
# - Fast, sem Docker: estilo, scripts, arquitetura, regras de domínio e front. Roda antes de cada push;
# - Integration: ensaio de atualização do banco, retratos da API e testes de banco;
# - Portraits: só os retratos, da API e das telas; com -Update, grava os atuais por cima, para revisar a diferença no git;
# - E2E: as jornadas no navegador, com o ambiente inteiro no ar; com -Built, que só o CI usa, sobre o que outro job já compilou;
# - Operations: cadastro de um cliente do ERP, carga, parada forçada da API, cópia e restauração do banco, com o ambiente inteiro no
#   ar; aceita -Built, como o E2E;
# - All: tudo o que o CI exige, menos o Sonar.
# Cada execução usa um projeto do Compose só dela, com banco em memória, e o remove no fim. O All cobra a cobertura também das linhas
# que mudaram desde -Base.
param([string]$Base = 'origin/master', [ValidateSet('All','Fast','Integration','E2E','Operations','Portraits')][string]$Stage = 'All',
    [ValidateRange(1,65535)][int]$DatabasePort = 55443, [ValidateRange(1,65535)][int]$WebPort = 18091, [switch]$Update, [switch]$Built)
. "$PSScriptRoot/common.ps1"
if ($Update -and $Stage -ne 'Portraits') { throw '-Update só vale com -Stage Portraits' }
if ($Built -and ($Stage -notin 'E2E','Operations' -or -not $env:CI)) {
    throw '-Built só vale com -Stage E2E ou Operations, no CI: aqui o que está compilado pode ser antigo'
}
if ($Stage -in 'All','Fast') {
    Get-ChildItem scripts/test_*.py | ForEach-Object { python $_.FullName }
    # Ruff fixado por hash num ambiente próprio: o que o Sonar acusaria nos scripts cai aqui, antes do merge.
    $lint = Initialize-Python 'lint-python' 'scripts/lint-requirements.txt'
    & $lint -m ruff check
    python scripts/catalog.py
    Frontend @('run','lint')
    Frontend @('run','typecheck')
    Frontend @('run','api:types')
    git diff --exit-code -- frontend/packages/shared/src/api/schema.d.ts
    Frontend @('test')
    python scripts/check_test_results.py reports/ui.xml
    & $Gradle ktlintCheck detekt test '-PtestSuite=architecture'
    python scripts/check_test_results.py
}
if ($Stage -eq 'Fast') {
    & $Gradle test '-PtestSuite=unit'
    python scripts/check_test_results.py
    return
}
if ($Stage -eq 'All') {
    Frontend @('audit','--audit-level=high')
    python scripts/advisories.py
}

Invoke-Isolated {
    $project = 'finance-check-' + [guid]::NewGuid().ToString('N')
    $env:COMPOSE_FILE = $VerifyCompose
    if ($Stage -in 'All','Operations') { $env:COMPOSE_FILE += "$([IO.Path]::PathSeparator)infra/compose.operations.yaml" }
    $env:DB_PORT = "$DatabasePort"
    $env:WEB_PORT = "$WebPort"
    $env:WEB_ORIGIN = "http://localhost:$WebPort"
    # O login fica em outro endereço que não o da página, como na instalação de quem já tem um: para o navegador são duas origens.
    $env:LOGIN_ORIGIN = "http://127.0.0.1:$WebPort"
    $env:DB_URL = "jdbc:mariadb://localhost:$DatabasePort/finance"
    $env:DB_USER = 'finance'
    $env:DB_PASSWORD = New-Secret
    $env:FINANCE_VERIFY_ROOT_PASSWORD = New-Secret
    $env:FINANCE_APP_PASSWORD = New-Secret
    $env:FINANCE_DIRECTORY_SECRET = New-Secret
    $env:FINANCE_IDENTITY_ADMIN_PASSWORD = New-Secret
    # A verificação usa os dados inventados (seed/demo). O emissor e o endereço das chaves são os que o compose.yaml dá à API: ela
    # pode subir depois sobre o banco que os testes migraram. Os testes não contatam o diretório; só conferem que está configurado.
    $env:FINANCE_DEMO = 'true'
    $env:FINANCE_DEMO_ISSUER = "$env:LOGIN_ORIGIN/auth/realms/demonstracao"
    $env:FINANCE_DEMO_JWKS = 'http://identity:8080/auth/realms/demonstracao/protocol/openid-connect/certs'
    $env:FINANCE_DIRECTORY_BASE = 'http://identity:8080/auth'
    $env:FINANCE_DIRECTORY_SECRETS = '/run/secrets'
    # Os testes usam a conta que só lê e grava dados, como a API; as migrações, a dona do esquema.
    function Use-DataAccount([scriptblock]$Tests) {
        Invoke-Isolated {
            $env:DB_MIGRATE_USER, $env:DB_MIGRATE_PASSWORD = $env:DB_USER, $env:DB_PASSWORD
            $env:DB_USER, $env:DB_PASSWORD = 'finance_app', $env:FINANCE_APP_PASSWORD
            & $Tests
        }
    }
    # Os retratos (system-portrait.txt e http-portrait.txt) leem o banco recém-semeado, antes de qualquer teste que grave. O
    # resultado fica em reports/portrait, porque a rodada seguinte do Gradle apaga o dela. Se um retrato diverge, o atual
    # (finance/app/build/portrait) vai junto, para comparar com o comitado.
    function Invoke-Portrait {
        Remove-Item finance/app/build/portrait, reports/portrait -Recurse -ErrorAction Ignore
        try { & $Gradle test --rerun '-PtestSuite=portrait' }
        finally {
            New-Item -ItemType Directory -Force reports/portrait | Out-Null
            Copy-Item finance/app/build/test-results/test/TEST-finance.portrait.*.xml, finance/app/build/portrait/*.txt reports/portrait/ -ErrorAction Ignore
        }
    }
    # A página, o login e a API no ar, sobre o banco recém-semeado: os testes do Gradle gravaram no que eles usaram.
    function Start-Screens {
        if ($Stage -in 'All','Portraits') { docker compose -p $project up -d --wait --force-recreate db }
        # O que os contêineres montam é refeito: o estágio nunca testa uma compilação antiga.
        if (-not $Built) { Build-Finance }
        Start-Finance $project $WebPort
        Frontend @('exec','--','playwright','install','chromium')
    }
    function Invoke-Browser([string]$Report, [string[]]$Selection) {
        $env:PLAYWRIGHT_JUNIT_OUTPUT_NAME = "../reports/$Report.xml"
        Frontend (@('run','e2e','--') + $Selection)
    }
    $failure = $null
    try {
        New-Item -ItemType Directory -Force reports | Out-Null
        Remove-Item reports/compose.log -ErrorAction Ignore
        docker compose -p $project up -d --wait db
        if ($Stage -in 'All','Integration') {
            & "$PSScriptRoot/upgrade.ps1" -Project $project
            # No CI, as suítes unitária e de arquitetura rodam em outros jobs, e o relatório de cobertura soma as execuções delas.
            $suite = if ($Stage -eq 'All') { 'all' } else { 'integration' }
            Use-DataAccount { Invoke-Portrait; & $Gradle test --rerun jacocoTestReport "-PtestSuite=$suite" }
            python scripts/check_test_results.py
        }
        if ($Stage -eq 'Portraits') {
            # O inventário vem antes, dos resultados que os estágios anteriores deixaram: o Gradle dos retratos os apaga.
            if ($Update) { python scripts/inventory.py --update }
            $env:FINANCE_PORTRAIT_UPDATE = "$($Update.IsPresent)".ToLowerInvariant()
            Use-DataAccount { Invoke-Portrait }
            Start-Screens
            Invoke-Browser 'portrait' 'portrait.spec.ts'
        }
        if ($Stage -in 'All','E2E') {
            Start-Screens
            # O retrato das telas lê a demonstração intocada, antes de qualquer jornada gravar nela.
            Invoke-Browser 'portrait' 'portrait.spec.ts'
            # A marca tira as duas specs que rodam sozinhas: uma alternância ('|') na expressão seria um pipe para o npm.cmd.
            Invoke-Browser 'journeys' '--grep-invert', '@sozinho'
            docker compose -p $project restart api
            Wait-Endpoint "$env:WEB_ORIGIN/api/ready"
            Invoke-Browser 'history' 'history.spec.ts'
        }
        if ($Stage -in 'All','Operations') {
            if ($Stage -eq 'Operations') { Start-Screens }
            # O Playwright derruba a API e troca o banco por um vazio, e o cadastro cria um realm: é por aqui que os comandos dos dois
            # só alcançam este projeto.
            $env:COMPOSE_PROJECT_NAME = $project
            # O cadastro de um cliente do ERP, no Keycloak e no banco de verdade.
            python scripts/check_onboarding.py
            $env:FINANCE_COMPARE_PYTHON = Initialize-Python 'migration-python' 'scripts/migration-requirements.txt'
            $env:FINANCE_COMPARE_PASSWORD = $env:DB_PASSWORD
            Invoke-Browser 'operations' '--config', 'operations.config.ts'
        }
        if ($Stage -eq 'All') {
            python scripts/coverage.py --base $Base
            python scripts/acceptance.py
            python scripts/inventory.py --check
            # Cada rota, permissão, página e fato está no mapa, e cada prova citada passou nesta execução.
            python scripts/behavior_map.py
        }
    } catch {
        # O lado do servidor da falha, que os contêineres levam com eles. O erro mostrado é sempre este, e não o de guardar o log ou
        # o de remover os contêineres.
        $failure = $_
        try { docker compose -p $project logs --no-color --timestamps > reports/compose.log }
        catch { Write-Warning "Log dos contêineres indisponível: $_" }
        throw $failure
    } finally {
        try { docker compose -p $project down -v --remove-orphans }
        catch {
            if (-not $failure) { throw }
            Write-Warning "Contêineres do projeto $project não removidos: $_"
        }
    }
}

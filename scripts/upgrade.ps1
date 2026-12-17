# Ensaia a atualização do banco, da versão na master para esta revisão, dentro do projeto descartável do verify.ps1:
# 1. instala do zero num banco com a collation padrão do servidor, que pode não ser a nossa;
# 2. instala a versão da master em outro banco e sobe esta revisão por cima, sem perder registro;
# 3. compara os dois: o banco que subiu de versão tem o mesmo esquema do instalado do zero.
param([Parameter(Mandatory)][string]$Project, [string]$From)
. "$PSScriptRoot/common.ps1"
if ($Project -notmatch '^finance-check-[0-9a-f]{32}$') { throw 'Use verify.ps1' }

# A master do servidor quando o clone a tem; senão, a local. Rebase antes se a master ganhou migrações que faltam aqui.
if (-not $From) {
    $From = @(git for-each-ref '--format=%(refname)' refs/heads/master refs/remotes/origin/master)[-1]
    if (-not $From) { throw 'Sem a master para o ensaio: busque o histórico (git fetch origin master) ou use -From' }
    # Só até a fundação entrar na master: tirar na Tarefa 12, depois do merge. Enquanto a master não tem pasta db/ nenhuma, o ensaio
    # parte desta própria revisão e percorre o mesmo caminho, sem provar uma atualização entre versões diferentes.
    if (-not (git ls-tree -r --name-only $From | Select-String -SimpleMatch '/src/main/resources/db/' -Quiet)) {
        Write-Warning "$From NÃO TEM BANCO: o ensaio parte de HEAD e compara esta revisão com ela mesma"
        $From = 'HEAD'
    }
}
Write-Host "Ensaio de atualização a partir de $From ($(git rev-parse --short "$From^{commit}"))"
Invoke-Isolated {
    $env:COMPOSE_FILE = $VerifyCompose
    $workspace = (New-Item -ItemType Directory -Force "build/upgrade/$Project").FullName
    try {
        $recent = "$workspace/recent"
        git archive --format=zip --output="$recent.zip" $From
        Expand-Archive "$recent.zip" $recent
        # Migrations aceita uma raiz só: o db/ e o seed/ de cada módulo da revisão antiga vão para uma pasta.
        $resources = "$workspace/resources".Replace('\', '/')
        foreach ($folder in Get-Item "$recent/*/*/src/main/resources") {
            foreach ($file in Get-ChildItem -LiteralPath $folder.FullName -Recurse -File) {
                $name = [IO.Path]::GetRelativePath($folder.FullName, $file.FullName)
                if ($name -notmatch '^(db|seed)[\\/]') { continue }
                $target = Join-Path $resources $name
                if (Test-Path -LiteralPath $target) { throw "$name aparece em mais de um módulo de $From" }
                New-Item -ItemType Directory -Force (Split-Path $target) | Out-Null
                Copy-Item -LiteralPath $file.FullName $target
            }
        }
        if (-not (Test-Path "$resources/db")) { throw "Nenhum db/ em $From" }

        # As provas do ensaio: o check_test_results.py cobra daqui os testes que a integração pula.
        $evidence = 'reports/upgrade'
        Remove-Item $evidence -Recurse -ErrorAction Ignore
        New-Item -ItemType Directory -Force $evidence | Out-Null

        function New-Database([string]$Name, [string]$Collation) {
            "CREATE DATABASE $Name CHARACTER SET utf8mb4 COLLATE $Collation; GRANT ALL ON $Name.* TO 'finance'@'%';" |
                docker compose -p $Project exec -T db sh -c 'MYSQL_PWD="$MARIADB_ROOT_PASSWORD" exec mariadb -u root'
            $env:DB_URL = $env:DB_URL -replace '/[^/]+$', "/$Name"
        }
        function Invoke-Rehearsal([string]$Class, [string]$Report) {
            & $Gradle :finance:app:test --rerun --tests "finance.$Class"
            Copy-Item "finance/app/build/test-results/test/TEST-finance.$Class.xml" "$evidence/$Report.xml"
        }
        function Save-Schema([string]$Database) {
            & $python scripts/database_compare.py snapshot --port $env:DB_PORT --user finance --database $Database |
                Set-Content -Encoding utf8NoBOM "$workspace/$Database.json"
            return Get-Content -Raw "$workspace/$Database.json"
        }

        $env:FINANCE_COMPARE_PASSWORD = $env:DB_PASSWORD
        $python = Initialize-Python 'migration-python' 'scripts/migration-requirements.txt'
        New-Database finance_server_default utf8mb4_uca1400_ai_ci
        $env:FINANCE_SERVER_DEFAULT_COLLATION = 'check'
        Invoke-Rehearsal ServerCollationTest server-collation
        $env:FINANCE_SERVER_DEFAULT_COLLATION = $null
        $fresh = Save-Schema finance_server_default

        New-Database finance_upgrade_recent utf8mb4_nopad_bin
        $env:FINANCE_RECENT_COUNTS = "$workspace/recent-counts.txt"
        $env:FINANCE_MIGRATIONS_ROOT = "filesystem:$resources/"
        $env:FINANCE_RECENT_UPGRADE = 'install'
        Invoke-Rehearsal RecentUpgradeTest install
        $env:FINANCE_MIGRATIONS_ROOT = $null
        $env:FINANCE_RECENT_UPGRADE = 'check'
        try { Invoke-Rehearsal RecentUpgradeTest recent } catch {
            throw "O banco de $From não chega a esta revisão. Se o Flyway acusou ``checksum mismatch``, uma migração já publicada mudou: " +
                "devolva o arquivo como estava e ponha a correção numa migração nova, sem rodar o ``repair``. $_"
        }
        $upgraded = Save-Schema finance_upgrade_recent
        "[$fresh,$upgraded]" | & $python scripts/database_compare.py diff
    } finally { Remove-Item -LiteralPath $workspace -Recurse -Force -ErrorAction Ignore }
}

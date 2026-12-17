# Sobe o ambiente local com a demonstração. As contas e a senha delas estão em infra/realm.json.
. "$PSScriptRoot/common.ps1"
$project = 'lufan-financeiro-dev'
Invoke-Isolated {
    $env:COMPOSE_FILE = $LocalCompose
    $env:DB_PORT = '55442'
    $env:WEB_PORT = '18090'
    if (-not (Test-Path -LiteralPath $DirectorySecret)) {
        if (docker volume ls --quiet --filter "name=^${project}_identity-data$") {
            throw "O login local já existe, mas o segredo dele não está em $DirectorySecret. Recomece do zero com scripts/down.ps1 -Volumes."
        }
        New-Item -ItemType Directory -Force (Split-Path $DirectorySecret) | Out-Null
        [IO.File]::WriteAllText($DirectorySecret, (New-Secret))
    }
    $env:FINANCE_DIRECTORY_SECRET = [IO.File]::ReadAllText($DirectorySecret)
    # O Compose só carrega a demonstração quando pedido.
    if (-not $env:FINANCE_DEMO) { $env:FINANCE_DEMO = 'true' }
    Build-Finance
    Start-Finance $project 18090
}
Write-Host 'Lufan Financeiro disponível em http://localhost:18090'

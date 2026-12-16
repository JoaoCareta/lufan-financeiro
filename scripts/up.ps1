# Sobe o ambiente local com a demonstração. As contas e a senha delas estão em infra/realm.json.
. "$PSScriptRoot/common.ps1"
$env:DB_PORT = '55442'
$env:WEB_PORT = '18090'
# O segredo do cliente de serviço do diretório fica no volume do Keycloak desde a primeira subida: o mesmo vale nas seguintes.
$secret = Join-Path (Get-Location).Path '.finance-local/directory.secret'
if (-not (Test-Path -LiteralPath $secret)) {
    New-Item -ItemType Directory -Force (Split-Path $secret) | Out-Null
    [IO.File]::WriteAllText($secret, (New-Secret))
}
$env:FINANCE_DIRECTORY_SECRET = [IO.File]::ReadAllText($secret)
# O Compose só carrega a demonstração quando pedido.
if (-not $env:FINANCE_DEMO) { $env:FINANCE_DEMO = 'true' }
Build-Finance
Start-Finance 'lufan-financeiro-dev' 18090
Write-Host 'Lufan Financeiro disponível em http://localhost:18090'

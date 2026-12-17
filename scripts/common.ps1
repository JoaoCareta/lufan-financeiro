$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Set-Location (Split-Path $PSScriptRoot)
$Gradle = if ($IsWindows) { '.\gradlew.bat' } else { './gradlew' }
$Npm = if ($IsWindows) { 'npm.cmd' } else { 'npm' }
# Roda $IsolatedRun e devolve o ambiente como estava, mesmo quando ele falha. Todo script que cria ou muda uma variável passa por aqui: as
# de um estágio, como o COMPOSE_FILE com o banco em memória, não valem para o comando seguinte no mesmo terminal.
function Invoke-Isolated([scriptblock]$IsolatedRun) {
    $before = [Environment]::GetEnvironmentVariables()
    try { & $IsolatedRun }
    finally {
        foreach ($name in [Environment]::GetEnvironmentVariables().Keys) {
            if (-not $before.Contains($name)) { Remove-Item -LiteralPath "Env:$name" }
        }
        foreach ($name in $before.Keys) { [Environment]::SetEnvironmentVariable($name, $before[$name]) }
    }
}
# Os arquivos do Compose de cada ambiente. Todo script que chama o Compose atribui um deles ao COMPOSE_FILE.
$LocalCompose = 'compose.yaml'
$VerifyCompose = 'compose.yaml', 'infra/compose.verify.yaml' -join [IO.Path]::PathSeparator
# O segredo do cliente de serviço do diretório, gravado no volume do Keycloak na primeira subida. Os volumes são um só para todas as
# cópias do projeto nesta máquina, e por isso o arquivo fica fora delas.
$DirectorySecret = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'lufan-financeiro/directory.secret'
# Uma senha que só vale para o ambiente que a gerou.
function New-Secret { [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
# Um ambiente Python só com os pacotes da lista, fixados por hash, em build/; devolve o executável dele.
function Initialize-Python([string]$Name, [string]$Requirements) {
    $venv = Join-Path (Get-Location).Path "build/$Name"
    $python = Join-Path $venv $(if ($IsWindows) { 'Scripts/python.exe' } else { 'bin/python' })
    if (-not (Test-Path -LiteralPath $python)) { python -m venv $venv }
    & $python -m pip install --disable-pip-version-check -q --require-hashes --only-binary=:all: -r $Requirements
    return $python
}
function Frontend([string[]]$Arguments) {
    Push-Location frontend
    try { & $Npm @Arguments } finally { Pop-Location }
}
function Wait-Endpoint([string]$Url) {
    for ($attempt = 0; $attempt -lt 90; $attempt++) {
        try { Invoke-RestMethod -Uri $Url -TimeoutSec 4 | Out-Null; return }
        catch { Start-Sleep -Seconds 2 }
    }
    throw "Serviço indisponível em $Url"
}
# Os contêineres montam o que sai daqui: finance/app/build/install e frontend/dist.
function Build-Finance {
    & $Gradle installDist
    Frontend @('run','build')
}
function Start-Finance([string]$Project, [int]$Port) {
    docker compose -p $Project up -d api identity web
    docker compose -p $Project restart api
    Wait-Endpoint "http://localhost:$Port/api/ready"
    Wait-Endpoint "http://localhost:$Port/auth/realms/demonstracao/.well-known/openid-configuration"
}

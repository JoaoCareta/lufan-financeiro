$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Set-Location (Split-Path $PSScriptRoot)
$Gradle = if ($IsWindows) { '.\gradlew.bat' } else { './gradlew' }
$Npm = if ($IsWindows) { 'npm.cmd' } else { 'npm' }
# Uma senha que só vale para o ambiente que a gerou.
function New-Secret { [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
# Um ambiente Python só com os pacotes da lista, em build/; devolve o executável dele.
function Initialize-Python([string]$Name, [string[]]$Install) {
    $venv = Join-Path (Get-Location).Path "build/$Name"
    $python = Join-Path $venv $(if ($IsWindows) { 'Scripts/python.exe' } else { 'bin/python' })
    if (-not (Test-Path -LiteralPath $python)) { python -m venv $venv }
    & $python -m pip install --disable-pip-version-check -q @Install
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

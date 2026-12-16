# Desliga o ambiente local. O banco e os logins ficam nos volumes; para começar do zero, acrescente -Volumes.
param([switch]$Volumes)
. "$PSScriptRoot/common.ps1"
$arguments = @(if ($Volumes) { '-v' })
docker compose -p lufan-financeiro-dev down @arguments
if ($Volumes) { Remove-Item .finance-local/directory.secret -ErrorAction Ignore }

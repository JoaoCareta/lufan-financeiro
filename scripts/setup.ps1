# Prepara a máquina: confere o Docker, baixa as dependências, compila os testes e liga o gancho que roda o Fast antes do push.
. "$PSScriptRoot/common.ps1"
docker info --format '{{.ServerVersion}}'
try { & $Gradle --version } catch {
    python scripts/cache_wrapper.py
    & $Gradle --version
}
Frontend @('ci','--no-audit','--ignore-scripts')
& $Gradle testClasses
git config core.hooksPath .githooks

"""Lista única dos módulos do Gradle para os scripts, lida do settings. Nenhuma lista volta vazia: vazio reprova."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
INCLUDE = re.compile(r"\binclude\(([^)]*)\)")
KOTLIN_MAIN = "src/main/kotlin"
BUILD_SCRIPT = "*.gradle.kts"


def present(found, what):
    if not found:
        raise SystemExit(f"Nenhum {what} encontrado")
    return found


def modules(root=ROOT):
    """Pastas dos projetos do `include(...)` do settings."""
    if not (root / "settings.gradle.kts").is_file():
        raise SystemExit(f"settings.gradle.kts ausente em {root}")
    settings = re.sub(r"//.*", "", (root / "settings.gradle.kts").read_text(encoding="utf-8"))
    folders = [root / name.strip(":").replace(":", "/")
               for args in INCLUDE.findall(settings) for name in re.findall(r'"([^"]+)"', args)]
    if missing := [folder.relative_to(root).as_posix() for folder in folders if not folder.is_dir()]:
        raise SystemExit(f"Módulo sem pasta: {', '.join(missing)}")
    return present(folders, "módulo do Gradle")


def main_roots(root=ROOT):
    """As pastas de código Kotlin de produção; `tools/` é Java e fica de fora."""
    return present([m / KOTLIN_MAIN for m in modules(root) if (m / KOTLIN_MAIN).is_dir()], KOTLIN_MAIN)


def contexts(root=ROOT):
    """Os contextos do código: o segundo nome do pacote, em `finance.<contexto>`."""
    return present(sorted({package.name for main in main_roots(root) for package in (main / "finance").glob("*") if package.is_dir()}),
                   "contexto")


def build_files(root=ROOT):
    logic = [p for p in (root / "build-logic").rglob(BUILD_SCRIPT) if "build" not in p.relative_to(root).parts[1:]]
    return [root / "settings.gradle.kts", *(p for m in modules(root) for p in sorted(m.glob(BUILD_SCRIPT))), *sorted(logic)]


def lockfiles(root=ROOT):
    """Os locks dos módulos e o do build-logic, que é o classpath dos plugins do Gradle."""
    return present([p for folder in (*modules(root), root / "build-logic") if (p := folder / "gradle.lockfile").is_file()],
                   "gradle.lockfile")

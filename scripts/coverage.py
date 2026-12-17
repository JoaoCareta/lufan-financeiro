"""Exige 90% de linhas e de ramos em cada módulo, no total e no que mudou desde a base, pelos relatórios JaCoCo e LCOV.

Um módulo é uma pasta: cada projeto do settings.gradle.kts com código Kotlin e cada pacote de frontend/packages. Um módulo novo
entra na conta sozinho.
"""
import argparse
import json
import re
import subprocess
from collections import defaultdict
from pathlib import Path
from xml.etree import ElementTree as ET

from modules import KOTLIN_MAIN, ROOT, main_roots, present

JACOCO = "finance/app/build/reports/jacoco/test/jacocoTestReport.xml"
LCOV = "frontend/coverage/lcov.info"
# Linha que começa uma declaração sem código, continua a de cima ou a fecha.
DECLARATION = re.compile(r"(?:export )?(?:type|interface)\b|import\b|export (?:\*|\{).* from |//|/\*|[ })\]|]")


def relative(path):
    return path.relative_to(ROOT).as_posix()


def sources():
    """Pasta de código de produção → nome do módulo."""
    packages = present(sorted(ROOT.glob("frontend/packages/*/src")), "pacote do front")
    return {f"{relative(main)}/": relative(main).removesuffix(f"/{KOTLIN_MAIN}") for main in main_roots()} | {
        f"{relative(folder)}/": relative(folder.parent) for folder in packages}


MODULES = sources()


def source(mains, package, name):
    """Caminho do arquivo do relatório JaCoCo: o main_root de algum módulo que tem `package/name`."""
    paths = [r / package / name for r in mains]
    return relative(next((p for p in paths if p.is_file()), paths[0]))


def observations():
    """Arquivo → linha → [linha coberta, 1, ramos cobertos, ramos]. Um arquivo do relatório sem código fica sem linhas."""
    data = defaultdict(dict)
    mains = main_roots()
    for package in ET.parse(ROOT / JACOCO).findall("package"):
        for sourcefile in package.findall("sourcefile"):
            path = source(mains, package.get("name"), sourcefile.get("name"))
            for line in sourcefile.findall("line"):
                cb, mb = int(line.get("cb")), int(line.get("mb"))
                data[path][int(line.get("nr"))] = [int(int(line.get("ci")) > 0), 1, cb, cb + mb]
    for record in (ROOT / LCOV).read_text(encoding="utf-8").splitlines():
        tag, _, value = record.partition(":")
        if tag == "SF":
            path = value.replace(chr(92), "/")
        elif tag in ("DA", "BRDA"):
            parts = value.split(",")
            entry = data[path].setdefault(int(parts[0]), [0, 0, 0, 0])
            if tag == "DA":
                entry[:2] = [int(int(parts[1]) > 0), 1]
            else:
                entry[2] += int(parts[3] != "-" and int(parts[3]) > 0)
                entry[3] += 1
    return data


def changes(base):
    """Arquivo → linhas que mudaram desde a [base], com os arquivos ainda fora do git; nulo sem base."""
    if not base:
        return None
    # Só um nome de ref ou commit: um valor como "--output=x" viraria opção do git.
    if not re.fullmatch(r"\w[\w./-]*", base, re.ASCII):
        raise SystemExit(f"--base inválido: {base!r}")
    diff = subprocess.check_output(["git", "diff", "--no-ext-diff", "--no-renames", "-U0",
                                    "--merge-base", base, "--", *MODULES], text=True, encoding="utf8")
    selected = defaultdict(set)
    path = None
    for line in diff.splitlines():
        if line.startswith("+++ "):
            # O arquivo apagado termina em "+++ /dev/null" e não traz linha nova.
            path = line[6:] if line.startswith("+++ b/") else None
        elif line.startswith("@@") and path:
            start, count = re.search(r"\+(\d+)(?:,(\d+))? @@", line).groups()
            selected[path].update(range(int(start), int(start) + int(count or 1)))
    untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard", "--", *MODULES],
                                        text=True, encoding="utf8")
    for path in untracked.splitlines():
        if path.endswith((".kt", ".ts", ".tsx")):
            selected[path].update(range(1, len(Path(path).read_text(encoding="utf8").splitlines()) + 1))
    return selected


def scope_metrics(data, files, changed):
    """Soma linhas e ramos dos arquivos; com [changed], só as linhas alteradas de cada arquivo."""
    metrics = [0, 0, 0, 0]
    missing = []
    for path in files:
        for line, counters in data[path].items():
            if changed is not None and line not in changed[path]:
                continue
            metrics = [a+b for a, b in zip(metrics, counters, strict=True)]
            if counters[0] < counters[1] or counters[2] < counters[3]:
                missing.append(f"{path}:{line}")
    return metrics, missing


def evaluate(data, selected):
    result = {}
    errors = []
    for folder, module in MODULES.items():
        files = [path for path in data if path.startswith(folder)]
        if not files:
            errors.append("Relatório ausente: " + module)
        for scope in ["total", "alterado"]:
            metrics, missing = scope_metrics(data, files, selected if scope == "alterado" else None)
            key = module + "/" + scope
            result[key] = {"lines": metrics[:2], "branches": metrics[2:], "gaps": missing}
            for name, hit, total in [("linhas", *metrics[:2]), ("ramos", *metrics[2:])]:
                if hit * 100 < total * 90:
                    errors.append(f"{key} {name}: {hit}/{total}, abaixo de 90%; o que falta está em reports/coverage.json, em `gaps`")
    return result, errors


def executable(source_code):
    """O arquivo só de tipos, importações, reexportações e comentários não gera registro de cobertura. O prettier deixa na primeira
    coluna só o começo de cada declaração."""
    return any(line and not DECLARATION.match(line) for line in source_code.splitlines())


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base")
    base = parser.parse_args().base
    selected = changes(base)
    if base:
        commit = subprocess.check_output(["git", "merge-base", base, "HEAD"], text=True).strip()
        print(f"Linhas alteradas: desde {base}, a partir do commit comum {commit[:9]}")
    else:
        print("Linhas alteradas: NÃO conferidas, porque falta --base")
    data = observations()
    result, errors = evaluate(data, selected)
    # Só o front pode deixar um arquivo de fora; o JaCoCo lê todas as classes de cada módulo e só omite a que não tem código.
    missing = {relative(p): p for p in ROOT.glob("frontend/packages/*/src/**/*.ts*")}.items()
    errors += [f"Arquivo sem relatório: {name}" for name, path in sorted(missing)
               if name not in data and not name.endswith(".d.ts") and executable(path.read_text(encoding="utf-8"))]
    (ROOT / "reports").mkdir(exist_ok=True)
    (ROOT / "reports/coverage.json").write_text(json.dumps({"base": base, "modules": result}, indent=2), encoding="utf-8")
    for key, found in result.items():
        print(key, "linhas", found["lines"], "ramos", found["branches"])
    if errors:
        raise SystemExit("\n".join(errors))


if __name__ == "__main__":
    main()

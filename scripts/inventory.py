"""Inventário dos testes aprovados (docs/qa/testes.txt): uma linha `<suíte>|<Classe>#<método>` por teste.

Um teste do inventário que some, é pulado ou falha reprova. A suíte não depende de qual execução gerou o XML, para o inventário
valer em qualquer estágio:
- testes do Gradle, pela tag da classe, como o filtro -PtestSuite: unit, architecture, portrait; sem essas, integration;
- Vitest (reports/ui.xml): ui; Playwright: e2e.
"""
import argparse
import json
import re
import sys
from pathlib import Path

from junit import PASSED, SKIPPED, all_reports, cases, summary
from modules import ROOT, modules

INVENTORY = Path("docs/qa/testes.txt")
OPENAPI = Path("docs/openapi.json")
COMMANDS = {"post", "put", "patch", "delete"}
# O teste de concorrência leva @Tag("concurrency") e, logo abaixo, @Races("PUT /api/...").
RACED = re.compile(r'@Tag\("concurrency"\)\s+@Races\(([^)]*)\)')
ROUTE = re.compile(r'"([A-Z]+ /[^"]+)"')
TAG = re.compile(r'@Tag\("(\w+)"\)\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:\w+\s+)*class\s+(\w+)')
GRADLE_SUITES = {"unit", "architecture", "portrait"}
FRONTEND = re.compile(r"\.(?:spec|test)\.tsx?$")


def test_sources(root):
    return [source.read_text(encoding="utf-8") for module in modules(root) for source in (module / "src/test/kotlin").rglob("*.kt")]


def results(root):
    """Linha do inventário → resultado, somando todas as execuções."""
    tags = {name: tag for source in test_sources(root) for tag, name in TAG.findall(source)}
    found = {}
    for report in all_reports(root):
        for owner, name, outcome in cases(report):
            if FRONTEND.search(owner):
                line = f"{'ui' if report.stem == 'ui' else 'e2e'}|{owner.replace(chr(92), '/')}#{name}"
            else:
                tag = tags.get(owner.split("$")[0].rsplit(".", 1)[-1])
                line = f"{tag if tag in GRADLE_SUITES else 'integration'}|{owner}#{name.split('(')[0]}"
            found.setdefault(line, set()).add(outcome)
    return {line: summary(outcomes) for line, outcomes in found.items()}


def command_routes(root):
    """As rotas de comando do contrato, `MÉTODO /caminho` como no openapi.json."""
    paths = json.loads((root / OPENAPI).read_text(encoding="utf-8"))["paths"]
    return {f"{method.upper()} {path}" for path, operations in paths.items() for method in operations if method in COMMANDS}


def unraced(root):
    """As rotas de comando sem teste de concorrência: toda uma precisa do seu."""
    raced = {route for source in test_sources(root) for routes in RACED.findall(source) for route in ROUTE.findall(routes)}
    return sorted(command_routes(root) - raced)


def recorded(root):
    path = root / INVENTORY
    return set(path.read_text(encoding="utf-8").splitlines()) - {""} if path.is_file() else set()


def check(root):
    """(problemas, testes novos) da execução atual contra o inventário."""
    expected = recorded(root)
    if not expected:
        raise SystemExit(f"Inventário de testes ausente: {INVENTORY}. Gere-o com --update depois de verify.ps1 -Stage All.")
    found = results(root)
    problems = [f"{'pulado' if found.get(line) == SKIPPED else found.get(line, 'ausente')}: {line}"
                for line in sorted(expected) if found.get(line) != PASSED]
    new = sorted(line for line, outcome in found.items() if outcome == PASSED and line not in expected)
    return problems, new


def owner_of(line):
    """A classe ou a spec da linha, sem a suíte: quem troca de suíte não deixa as linhas antigas para trás."""
    return line.split("|", 1)[1].split("#", 1)[0]


def updated(root):
    """O inventário com a execução atual: entra o teste aprovado agora e sai o que a classe ou a spec, rodando, não tem mais.
    A classe que não rodou fica como estava."""
    found = results(root)
    ran = {owner_of(line) for line in found}
    kept = {line for line in recorded(root) if line in found or owner_of(line) not in ran}
    return sorted(kept | {line for line, outcome in found.items() if outcome == PASSED})


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--update", action="store_true")
    action.add_argument("--check", action="store_true")
    if parser.parse_args().update:
        lines = updated(ROOT)
        (ROOT / INVENTORY).parent.mkdir(parents=True, exist_ok=True)
        (ROOT / INVENTORY).write_text("".join(f"{line}\n" for line in lines), encoding="utf-8", newline="\n")
        print(f"{len(lines)} testes gravados em {INVENTORY}")
        return
    problems, new = check(ROOT)
    for line in new:
        print(f"Teste novo: {line}")
    for problem in problems:
        print(problem)
    if problems:
        sys.exit(f"{len(problems)} testes do inventário não foram aprovados nesta execução")
    print("Inventário de testes completo")


if __name__ == "__main__":
    main()

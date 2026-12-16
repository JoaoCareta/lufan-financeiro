"""Confere as dependências Maven resolvidas contra os avisos publicados no OSV: aviso HIGH ou CRITICAL reprova."""
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import urllib.request

from modules import lockfiles

REPORT = Path("reports/maven-advisories.json")
# Só o que se sabe ser menor passa: uma severidade que o OSV invente amanhã reprova.
TOLERATED = {"LOW", "MEDIUM", "MODERATE"}


def fetch(url, body=None):
    payload = json.dumps(body).encode() if body else None
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=40) as response:
        return json.load(response)


def rated(score):
    for floor, level in ((9, "CRITICAL"), (7, "HIGH"), (4, "MEDIUM")):
        if score >= floor:
            return level
    return "LOW"


def severity(advisory):
    doc = fetch("https://api.osv.dev/v1/vulns/" + advisory)
    if level := doc.get("database_specific", {}).get("severity"):
        return level
    # O deps.dev responde 0 quando não tem a nota: um aviso sem nota não é um aviso leve.
    score = fetch("https://api.deps.dev/v3/advisories/" + advisory).get("cvss3Score")
    if not score:
        raise SystemExit("Severidade pendente de análise: " + advisory)
    return rated(score)


def coordinates(paths):
    """`grupo:artefato:versão` de cada dependência do produto; o classpath dos plugins do Gradle (build-logic) fica fora."""
    return sorted({line.split("=")[0] for path in paths if path.parent.name != "build-logic"
                   for line in path.read_text(encoding="utf-8").splitlines() if not line.startswith("#") and ":" in line})


def affected(packages):
    """Cada aviso, com as dependências que ele atinge."""
    queries = [{"package": {"ecosystem": "Maven", "name": name}, "version": version}
               for name, version in (package.rsplit(":", 1) for package in packages)]
    matches = fetch("https://api.osv.dev/v1/querybatch", {"queries": queries})["results"]
    if len(matches) != len(queries):
        raise SystemExit("Inventário Maven incompleto")
    advisories = {}
    for package, result in zip(packages, matches, strict=True):
        if result.get("next_page_token"):
            raise SystemExit(f"O OSV cortou a lista de avisos de {package}")
        for issue in result.get("vulns", []):
            advisories.setdefault(issue["id"], []).append(package)
    return advisories


def inspect(packages):
    """O relatório: cada aviso com a severidade e as dependências."""
    advisories = affected(packages)
    with ThreadPoolExecutor(max_workers=8) as pool:
        levels = list(pool.map(severity, advisories))
    return {advisory: {"severity": level, "packages": advisories[advisory]}
            for advisory, level in zip(advisories, levels, strict=True)}


def blocking(report):
    return sorted(f"{advisory} {found['severity']}: {', '.join(found['packages'])}"
                  for advisory, found in report.items() if found["severity"] not in TOLERATED)


def main():
    packages = coordinates(lockfiles())
    report = inspect(packages)
    REPORT.parent.mkdir(exist_ok=True)
    REPORT.write_text(json.dumps(report, indent=2), encoding="utf-8")
    refused = blocking(report)
    print(f"{len(packages)} dependências Maven consultadas; {len(report)} avisos, {len(refused)} que reprovam.")
    if refused:
        raise SystemExit("\n".join(refused))


if __name__ == "__main__":
    main()

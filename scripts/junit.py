"""Os relatórios JUnit da execução, do Gradle, do Vitest e do Playwright, e o resultado de cada caso."""
from xml.etree import ElementTree

from modules import ROOT, modules, present

FAILED, SKIPPED, PASSED = "falhou", "pulada", "aprovada"


def gradle_reports(root=ROOT):
    return present([p for m in modules(root) for p in sorted(m.glob("build/test-results/test/TEST-*.xml"))],
                   "relatório JUnit do Gradle")


def rehearsal_reports(root=ROOT):
    """Os do ensaio de atualização (upgrade.ps1), que roda sozinho os testes que a integração pula."""
    return sorted((root / "reports/upgrade").glob("*.xml"))


def all_reports(root=ROOT):
    """reports/ (Vitest, Playwright, retratos e ensaio de atualização) e o Gradle de cada módulo."""
    return sorted((root / "reports").rglob("*.xml")) + gradle_reports(root)


def outcome(case):
    if case.find("failure") is not None or case.find("error") is not None:
        return FAILED
    return PASSED if case.find("skipped") is None else SKIPPED


def cases(report):
    """(classe ou arquivo, nome, resultado) dos casos de um relatório."""
    for case in ElementTree.parse(report).iter("testcase"):
        yield case.get("classname", ""), case.get("name", ""), outcome(case)


def summary(outcomes):
    """O resultado de um teste que rodou mais de uma vez: falhou > aprovada > pulada."""
    return next(found for found in (FAILED, PASSED, SKIPPED) if found in outcomes)

"""Reprova a execução com teste que falhou, com teste pulado ou sem teste nenhum aprovado.

Os relatórios são os do argumento ou, sem argumento, os do Gradle de todos os módulos e os do ensaio de atualização. Um teste pulado
só passa quando outro relatório da mesma execução o aprovou: o ensaio roda sozinho os testes que a integração pula.
"""
import sys

from junit import FAILED, PASSED, SKIPPED, cases, gradle_reports, rehearsal_reports, summary


def check(paths):
    runs = {}
    for path in paths:
        for owner, name, outcome in cases(path):
            runs.setdefault(f"{owner}#{name}", set()).add(outcome)
    results = {test: summary(outcomes) for test, outcomes in runs.items()}
    if refused := sorted(f"{result}: {test}" for test, result in results.items() if result in (FAILED, SKIPPED)):
        raise SystemExit("\n".join(refused))
    if PASSED not in results.values():
        raise SystemExit("Nenhum teste aprovado")
    return len(results)


if __name__ == "__main__":
    print(f"{check(sys.argv[1:] or gradle_reports() + rehearsal_reports())} testes aprovados")

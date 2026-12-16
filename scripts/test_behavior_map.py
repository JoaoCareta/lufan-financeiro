"""Conferência do mapa de comportamento contra o retrato, o menu e os relatórios de teste."""
import tempfile
import unittest
from pathlib import Path

from behavior_map import check, write

PORTRAIT = """\
route|GET /api/companies/{company}/people|finance.access.adapters.web.PeopleController#people|auth=RequiresAction:people.open|module=administration
permission|people.open
event|finance.access.api.PersonChanged
"""
MENU = 'export const menu: Entry[] = [\n  { page: "people", label: "Pessoas", action: "people.open" },\n];\n'
PEOPLE = """\
# Pessoas

Contexto: `access`.

## Telas e ações

| Tela | Ação (o que a pessoa faz) | Rota | Permissão | Prova |
|---|---|---|---|---|
| Pessoas › extrato | Abre o menu | `GET /api/companies/{company}/people` | `people.open` | `people.test.tsx › as duas abas` |

## Rotas

| Rota | Autorização | O que faz e regras | Prova |
|---|---|---|---|
| `GET  /api/companies/{company}/people` | `people.open` | Lista. | `PeopleTest#lists()`; `people.spec.ts › cadastro` |

## Regras de negócio

| Regra | Erro e mensagem | Prova |
|---|---|---|
| Nome obrigatório | 400 | `PeopleTest#rejects()` |

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `PersonChanged(company, id)` | Alteração | `CompanyChangeRelay` | `PeopleTest#lists()` |
"""
PLATFORM = """\
# Plataforma

Contexto: `shared`.

## Regras de negócio

| Módulo | Ações | Campos protegidos |
|---|---|---|
| Pessoas | `people.open` Consultar | — |
"""
GRADLE = """\
<testsuite name="finance.PeopleTest">
  <testcase name="lists()" classname="finance.PeopleTest"/>
  <testcase name="rejects()" classname="finance.PeopleTest"/>
</testsuite>
"""
VITEST = """\
<testsuites><testsuite name="tests/access/people.test.tsx">
  <testcase classname="tests/access/people.test.tsx" name="Pessoas &gt; as duas abas"/>
</testsuite></testsuites>
"""
PLAYWRIGHT = """\
<testsuites><testsuite name="people.spec.ts">
  <testcase name="cadastro" classname="people.spec.ts"/>
</testsuite></testsuites>
"""


class BehaviorMapTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.files = {
            "settings.gradle.kts": 'include(":finance:app")',
            "finance/app/src/test/resources/contract/system-portrait.txt": PORTRAIT,
            "frontend/packages/app/src/menu.ts": MENU,
            "docs/comportamento/acesso.md": PEOPLE,
            "docs/comportamento/plataforma.md": PLATFORM,
            "docs/comportamento/README.md": "`GET /api/companies/{company}/people` **sem prova**",
            "finance/app/build/test-results/test/TEST-finance.PeopleTest.xml": GRADLE,
            "reports/ui.xml": VITEST,
            "reports/journeys.xml": PLAYWRIGHT,
        }

    def gaps(self):
        for name, text in self.files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        return check(self.root)

    def test_complete_map_passes(self):
        self.assertEqual(self.gaps(), [])

    def test_route_without_a_row_fails(self):
        self.files["finance/app/src/test/resources/contract/system-portrait.txt"] += (
            "route|PUT /api/companies/{company}/people/{id}/photo|x.C#m|auth=-|module=-\n")
        self.assertEqual(self.gaps(), [
            "rota PUT /api/companies/{company}/people/{id}/photo: em nenhum arquivo do mapa"])

    def test_route_in_two_files_fails(self):
        self.files["docs/comportamento/outro.md"] = PEOPLE.replace("Pessoas", "Outro")
        gaps = self.gaps()
        self.assertIn("rota GET /api/companies/{company}/people: em mais de um arquivo (acesso.md, outro.md)", gaps)
        self.assertIn("fato PersonChanged: em mais de um arquivo (acesso.md, outro.md)", gaps)

    def test_proof_that_failed_fails(self):
        self.files["finance/app/build/test-results/test/TEST-finance.PeopleTest.xml"] = GRADLE.replace(
            '"rejects()" classname="finance.PeopleTest"/>',
            '"rejects()" classname="finance.PeopleTest"><failure message="x"/></testcase>')
        self.assertEqual(self.gaps(), ["acesso.md:21: prova não aprovada (falhou): PeopleTest#rejects()"])

    def test_skipped_proof_fails(self):
        self.files["reports/journeys.xml"] = PLAYWRIGHT.replace('classname="people.spec.ts"/>', 'classname="people.spec.ts"><skipped/></testcase>')
        self.assertEqual(self.gaps(), ["acesso.md:15: prova não aprovada (pulada): people.spec.ts › cadastro"])

    def test_proof_skipped_in_one_run_and_passed_in_another_passes(self):
        # O ensaio de atualização roda o teste com o banco preparado; a suíte inteira o pula depois.
        self.files["finance/app/build/test-results/test/TEST-finance.PeopleTest.xml"] = GRADLE.replace(
            '"rejects()" classname="finance.PeopleTest"/>',
            '"rejects()" classname="finance.PeopleTest"><skipped/></testcase>')
        self.files["reports/upgrade/recent.xml"] = GRADLE
        self.assertEqual(self.gaps(), [])

    def test_missing_proof_fails(self):
        self.files["docs/comportamento/acesso.md"] = PEOPLE.replace("`PeopleTest#rejects()`", "**sem prova**").replace(
            "`people.test.tsx › as duas abas`", "`people.test.tsx › outra coisa`")
        self.assertEqual(self.gaps(), [
            "acesso.md:9: prova não aprovada (ausente): people.test.tsx › outra coisa",
            "acesso.md:21: item sem prova: Nome obrigatório",
        ])

    def test_permission_fact_and_page_must_be_mapped(self):
        self.files["finance/app/src/test/resources/contract/system-portrait.txt"] += "permission|people.write\nevent|finance.access.api.PersonCreated\n"
        self.files["frontend/packages/app/src/menu.ts"] = MENU.replace("];", '  { page: "profiles", label: "Perfis" },\n];')
        self.assertEqual(self.gaps(), [
            "fato PersonCreated: em nenhum arquivo do mapa",
            "permissão people.write: em nenhum arquivo do mapa",
            "página profiles (Perfis): em nenhum arquivo do mapa",
        ])

    def test_write_adds_new_routes_and_facts_to_their_context_and_lists_the_rest(self):
        self.files["finance/app/src/test/resources/contract/system-portrait.txt"] += (
            "route|DELETE /api/companies/{company}/people/{id}|finance.access.adapters.web.PeopleController#remove|auth=-|module=-\n"
            "route|GET /api/health|org.springframework.Health#get|auth=-|module=-\n"
            "event|finance.access.api.PersonRemoved\n"
            "permission|people.write\n")
        self.files["docs/comportamento/plataforma.md"] += (
            "\n## Rotas\n\n| Rota | Autorização | O que faz e regras | Prova |\n|---|---|---|---|\n")
        # Sem relatório nenhum: o --write só lê o retrato, o menu e o mapa.
        del self.files["finance/app/build/test-results/test/TEST-finance.PeopleTest.xml"]
        self.save()
        self.assertEqual(write(self.root), [
            "acesso.md: rota DELETE /api/companies/{company}/people/{id} (descreva e prove)",
            "plataforma.md: rota GET /api/health (descreva e prove)",
            "acesso.md: fato PersonRemoved (descreva e prove)",
            "permissão people.write: em nenhum arquivo do mapa",
        ])
        people = (self.root / "docs/comportamento/acesso.md").read_text(encoding="utf-8")
        self.assertIn("`PeopleTest#lists()`; `people.spec.ts › cadastro` |\n"
                      "| `DELETE /api/companies/{company}/people/{id}` | **a descrever** | **a descrever** | **sem prova** |\n\n"
                      "## Regras de negócio", people)
        self.assertIn("| `CompanyChangeRelay` | `PeopleTest#lists()` |\n"
                      "| `PersonRemoved` | **a descrever** | **a descrever** | **sem prova** |\n", people)
        self.assertTrue((self.root / "docs/comportamento/plataforma.md").read_text(encoding="utf-8").endswith(
            "|---|---|---|---|\n| `GET /api/health` | **a descrever** | **a descrever** | **sem prova** |\n"))
        self.assertEqual(write(self.root), ["permissão people.write: em nenhum arquivo do mapa"])

    def test_a_context_without_a_file_fails(self):
        self.files["finance/app/src/test/resources/contract/system-portrait.txt"] += "event|finance.sales.api.SaleCreated\n"
        # O arquivo copiado de outro contexto, ainda com a linha dele, não é o do contexto novo.
        self.files["docs/comportamento/vendas.md"] = (
            "# Vendas\n\nContexto: `access`.\n\n## Fatos publicados\n\n| Fato | Prova |\n|---|---|\n| `SaleCreated` | `PeopleTest#lists()` |\n")
        self.assertEqual(self.gaps(), ["contexto sales: nenhum arquivo com a linha \"Contexto: `sales`\""])
        with self.assertRaisesRegex(SystemExit, "sales"):
            write(self.root)

    def save(self):
        for name, text in self.files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8", newline="\n")

    def test_missing_portrait_is_reported(self):
        del self.files["finance/app/src/test/resources/contract/system-portrait.txt"]
        with self.assertRaisesRegex(SystemExit, "system-portrait.txt"):
            self.gaps()

    def test_no_gradle_report_fails(self):
        del self.files["finance/app/build/test-results/test/TEST-finance.PeopleTest.xml"]
        with self.assertRaisesRegex(SystemExit, "JUnit"):
            self.gaps()


if __name__ == "__main__":
    unittest.main()

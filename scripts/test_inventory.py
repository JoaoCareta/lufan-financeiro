"""Conferência do inventário de testes contra os relatórios JUnit da execução, e da corrida de cada comando."""
import tempfile
import unittest
from pathlib import Path

from inventory import ROOT, check, unraced, updated

REPORT = "finance/app/build/test-results/test/TEST-finance.PartyTest.xml"
GRADLE = """\
<testsuite name="finance.PartyTest">
  <testcase name="lists()" classname="finance.PartyTest"/>
  <testcase name="rejects(String)[1]" classname="finance.PartyTest"/>
  <testcase name="rejects(String)[2]" classname="finance.PartyTest"/>
  <testcase name="saves()" classname="finance.StoreTest"/>
</testsuite>
"""
SOURCE = '@Tag("unit")\n@DisplayName("x")\ninternal class PartyTest {\n}\n'
PLAYWRIGHT = """\
<testsuites><testsuite name="party.spec.ts">
  <testcase name="cadastro" classname="party.spec.ts"/>
</testsuite></testsuites>
"""
INVENTORY = """\
e2e|party.spec.ts#cadastro
integration|finance.StoreTest#saves
ui|tests/party.test.tsx#cadastro
unit|finance.PartyTest#lists
unit|finance.PartyTest#rejects
"""


class TestInventoryTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.files = {
            "settings.gradle.kts": 'include(":finance:app")',
            "finance/app/src/test/kotlin/finance/PartyTest.kt": SOURCE,
            REPORT: GRADLE,
            "reports/journeys.xml": PLAYWRIGHT,
            "reports/ui.xml": PLAYWRIGHT.replace("party.spec.ts", "tests/party.test.tsx"),
            "docs/qa/testes.txt": INVENTORY,
        }

    def save(self):
        for name, text in self.files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")

    def check(self):
        self.save()
        return check(self.root)

    def test_same_tests_pass(self):
        self.assertEqual(self.check(), ([], []))

    def test_missing_test_fails(self):
        self.files["reports/ui.xml"] = "<testsuites/>"
        self.assertEqual(self.check()[0], ["ausente: ui|tests/party.test.tsx#cadastro"])

    def test_skipped_test_fails(self):
        self.files["reports/journeys.xml"] = PLAYWRIGHT.replace('classname="party.spec.ts"/>', 'classname="party.spec.ts"><skipped/></testcase>')
        self.assertEqual(self.check()[0], ["pulado: e2e|party.spec.ts#cadastro"])

    def test_without_reports_fails(self):
        for report in (REPORT, "reports/journeys.xml", "reports/ui.xml"):
            del self.files[report]
        (self.root / "finance/app").mkdir(parents=True)
        with self.assertRaisesRegex(SystemExit, "JUnit"):
            self.check()

    def test_without_inventory_fails(self):
        del self.files["docs/qa/testes.txt"]
        with self.assertRaisesRegex(SystemExit, "Inventário de testes ausente"):
            self.check()

    def test_new_test_passes_and_is_listed(self):
        self.files["reports/history.xml"] = PLAYWRIGHT.replace("party.spec.ts", "history.spec.ts")
        self.assertEqual(self.check(), ([], ["e2e|history.spec.ts#cadastro"]))

    def test_skipped_in_one_run_and_passed_in_another_passes(self):
        # O ensaio de atualização guarda em reports/upgrade o resultado do teste que a integração pula depois.
        self.files["reports/upgrade/recent.xml"] = GRADLE
        self.files[REPORT] = GRADLE.replace('classname="finance.StoreTest"/>', 'classname="finance.StoreTest"><skipped/></testcase>')
        self.assertEqual(self.check(), ([], []))

    def test_update_takes_this_run_and_keeps_classes_that_did_not_run(self):
        # Só a PartyTest rodou: perdeu o rejects e ganhou o counts. As outras classes e specs ficam como estavam.
        self.files[REPORT] = (
            '<testsuite name="finance.PartyTest">\n'
            '  <testcase name="lists()" classname="finance.PartyTest"/>\n'
            '  <testcase name="counts()" classname="finance.PartyTest"/>\n</testsuite>\n')
        del self.files["reports/journeys.xml"]
        del self.files["reports/ui.xml"]
        self.save()
        self.assertEqual(updated(self.root), [
            "e2e|party.spec.ts#cadastro",
            "integration|finance.StoreTest#saves",
            "ui|tests/party.test.tsx#cadastro",
            "unit|finance.PartyTest#counts",
            "unit|finance.PartyTest#lists",
        ])

    def test_update_moves_the_class_that_changed_suite(self):
        source = "finance/app/src/test/kotlin/finance/PartyTest.kt"
        self.files[source] = SOURCE.replace("unit", "architecture")
        self.save()
        self.assertEqual(updated(self.root), sorted(INVENTORY.replace("unit|", "architecture|").splitlines()))

    def test_update_keeps_a_test_skipped_in_this_run(self):
        self.files[REPORT] = GRADLE.replace(
            'name="lists()" classname="finance.PartyTest"/>', 'name="lists()" classname="finance.PartyTest"><skipped/></testcase>')
        self.save()
        self.assertEqual(updated(self.root), INVENTORY.splitlines())


RACE = '''\
class PartyTest {
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/parties/{id}", "PUT /api/companies/{company}/parties/{id}/status")
    fun twoPartiesWithTheSameKey() = Unit

    @Test
    @Races("DELETE /api/companies/{company}/parties/{id}")
    fun notTagged() = Unit
}
'''
OPENAPI = '{"paths": {"/api/companies/{company}/parties/{id}": {"get": {}, "put": {}, "delete": {}}, ' \
          '"/api/companies/{company}/parties/{id}/status": {"put": {}}}}'


class CommandRaceTest(unittest.TestCase):
    def test_command_without_concurrency_test_fails(self):
        # O DELETE só aparece num teste sem a tag; o GET não é comando.
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            files = {"settings.gradle.kts": 'include(":finance:parties")', "docs/openapi.json": OPENAPI,
                     "finance/parties/src/test/kotlin/PartyTest.kt": RACE}
            for name, text in files.items():
                (root / name).parent.mkdir(parents=True, exist_ok=True)
                (root / name).write_text(text, encoding="utf-8")
            self.assertEqual(["DELETE /api/companies/{company}/parties/{id}"], unraced(root))

    def test_every_command_of_the_repository_races(self):
        self.assertEqual([], unraced(ROOT))


if __name__ == "__main__":
    unittest.main()

"""A lista de módulos sai do settings, nenhum script passa com entrada vazia, e só o teste aprovado conta."""
import tempfile
import unittest
from pathlib import Path

import acceptance
import catalog
import check_test_results
from junit import gradle_reports
from modules import build_files, lockfiles, main_roots, modules

SUITE = '<testsuite><testcase name="{}" classname="finance.X">{}</testcase></testsuite>'


class Workspace(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)

    def write(self, name, text=""):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path


class ModulesTest(Workspace):
    def module(self, name="app"):
        self.write("settings.gradle.kts", f'include("{name}")\n')
        (self.root / name).mkdir()

    def test_includes_become_folders(self):
        settings = self.write("settings.gradle.kts", 'include(":platform:kernel", "finance:app")\n// include("velho")\n')
        self.write("platform/kernel/src/main/kotlin/finance/A.kt")
        report = self.write("finance/app/build/test-results/test/TEST-finance.ATest.xml", SUITE.format("ok()", ""))
        script = self.write("finance/app/build.gradle.kts")
        convention = self.write("build-logic/src/main/kotlin/finance.gradle.kts")
        self.write("build-logic/build/generated/copy.gradle.kts")
        locks = [self.write("finance/app/gradle.lockfile"), self.write("build-logic/gradle.lockfile")]
        self.assertEqual(modules(self.root), [self.root / "platform/kernel", self.root / "finance/app"])
        self.assertEqual(main_roots(self.root), [self.root / "platform/kernel/src/main/kotlin"])
        self.assertEqual(gradle_reports(self.root), [report])
        self.assertEqual(build_files(self.root), [settings, script, convention])
        self.assertEqual(lockfiles(self.root), locks)

    def test_listed_module_without_folder_fails(self):
        self.write("settings.gradle.kts", 'include("finance:app")\n')
        with self.assertRaisesRegex(SystemExit, "finance/app"):
            modules(self.root)

    def test_empty_lists_fail(self):
        with self.assertRaisesRegex(SystemExit, "settings"):
            modules(self.root)
        self.write("settings.gradle.kts")
        with self.assertRaisesRegex(SystemExit, "módulo"):
            modules(self.root)
        self.module()
        for listing, what in ((main_roots, "src/main/kotlin"), (gradle_reports, "JUnit"), (lockfiles, "lockfile"),
                              (acceptance.reconcile, "JUnit"), (catalog.check, "lockfile")):
            with self.subTest(what=what), self.assertRaisesRegex(SystemExit, what):
                listing(self.root)


class ResultsTest(Workspace):
    def result(self, *outcomes, name="x()"):
        """Um relatório por execução do mesmo teste: aprovado (`""`), `skipped`, `failure` ou `error`."""
        return [self.write(f"{name}-{number}.xml", SUITE.format(name, outcome and f"<{outcome}/>"))
                for number, outcome in enumerate(outcomes)]

    def test_nothing_approved_fails(self):
        with self.assertRaisesRegex(SystemExit, "Nenhum teste aprovado"):
            check_test_results.check([])

    def test_a_failure_fails_even_among_approved_tests(self):
        for outcome in ("failure", "error"):
            with self.subTest(outcome=outcome), self.assertRaisesRegex(SystemExit, r"falhou: finance.X#x\(\)"):
                check_test_results.check(self.result("", name="ok()") + self.result(outcome, ""))

    def test_a_skipped_test_fails_until_another_run_approves_it(self):
        with self.assertRaisesRegex(SystemExit, r"pulada: finance.X#x\(\)"):
            check_test_results.check(self.result("", name="ok()") + self.result("skipped"))
        self.assertEqual(check_test_results.check(self.result("skipped", "")), 1)


if __name__ == "__main__":
    unittest.main()

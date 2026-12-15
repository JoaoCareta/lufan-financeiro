"""A lista de módulos sai do settings, e nenhum relatório vazio passa por teste aprovado."""
import tempfile
import unittest
from pathlib import Path

import check_test_results
from modules import junit_reports, modules

PASSED = '<testsuite><testcase name="ok()" classname="finance.X"/></testsuite>'
SKIPPED = '<testsuite><testcase name="x()"><skipped/></testcase></testsuite>'


class ModulesTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)

    def write(self, name, text=""):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path

    def test_includes_become_folders(self):
        self.write("settings.gradle.kts", 'include(":platform:kernel", "finance:app")\n// include("velho")\n')
        (self.root / "platform/kernel").mkdir(parents=True)
        report = self.write("finance/app/build/test-results/test/TEST-finance.ATest.xml", PASSED)
        self.assertEqual(modules(self.root), [self.root / "platform/kernel", self.root / "finance/app"])
        self.assertEqual(junit_reports(self.root), [report])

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
        self.write("settings.gradle.kts", 'include("app")\n')
        (self.root / "app").mkdir()
        with self.assertRaisesRegex(SystemExit, "JUnit"):
            junit_reports(self.root)

    def test_only_an_approved_test_counts(self):
        skipped = self.write("TEST-skipped.xml", SKIPPED)
        for reports in ([], [skipped]):
            with self.assertRaisesRegex(SystemExit, "Nenhum teste aprovado"):
                check_test_results.check(reports)
        self.assertEqual(check_test_results.check([skipped, self.write("TEST-passed.xml", PASSED)]), 1)


if __name__ == "__main__":
    unittest.main()

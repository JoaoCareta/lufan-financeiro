"""O cenário de aceite só vale com todos os testes dele aprovados na classe certa, e todo contexto tem um."""
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import acceptance

CASE = '<testcase name="{}" classname="{}">{}</testcase>'


class AcceptanceTest(unittest.TestCase):
    def missing(self, *cases):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            report = root / "finance/app/build/test-results/test/TEST-finance.ATest.xml"
            report.parent.mkdir(parents=True)
            (root / "settings.gradle.kts").write_text('include(":finance:app")', encoding="utf-8")
            report.write_text("<testsuite>" + "".join(CASE.format(*case) for case in cases) + "</testsuite>", encoding="utf-8")
            with mock.patch.object(acceptance, "SCENARIOS", {"a": {"cenario": ("finance.ATest", ["first", "second"])}}):
                return acceptance.reconcile(root)["cenario"]["missing"]

    def test_every_test_of_the_scenario_must_pass_in_its_class(self):
        first = ("first()", "finance.ATest", "")
        self.assertEqual([], self.missing(first, ("second()", "finance.ATest", "")))
        self.assertEqual([], self.missing(first, ("second(ApplicationEvents)", "finance.ATest", "")))
        self.assertEqual(["second"], self.missing(first))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.BTest", "")))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.ATest", "<skipped/>")))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.ATest", "<failure/>")))

    def test_a_context_without_a_scenario_is_reported(self):
        self.assertEqual([], acceptance.uncovered())
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "settings.gradle.kts").write_text('include(":finance:sample")', encoding="utf-8")
            for context in ("access", "sample"):
                (root / "finance/sample/src/main/kotlin/finance" / context).mkdir(parents=True)
            self.assertEqual(["sample"], acceptance.uncovered(root))


if __name__ == "__main__":
    unittest.main()

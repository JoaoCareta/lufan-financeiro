"""O cenário de aceite só vale com todos os testes dele aprovados na classe certa."""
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
            with mock.patch.object(acceptance, "SCENARIOS", {"cenario": ("finance.ATest", ["first", "second"])}):
                return acceptance.reconcile(root)["cenario"]["missing"]

    def test_every_test_of_the_scenario_must_pass_in_its_class(self):
        first = ("first()", "finance.ATest", "")
        self.assertEqual([], self.missing(first, ("second()", "finance.ATest", "")))
        self.assertEqual(["second"], self.missing(first))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.BTest", "")))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.ATest", "<skipped/>")))
        self.assertEqual(["second"], self.missing(first, ("second()", "finance.ATest", "<failure/>")))


if __name__ == "__main__":
    unittest.main()

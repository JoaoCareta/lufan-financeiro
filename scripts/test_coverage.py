"""O portão de cobertura reprova o módulo abaixo de 90%, sem relatório ou esquecido, independentemente da cobertura de hoje."""
import subprocess
import unittest
from collections import defaultdict
from unittest import mock

from coverage import MODULES, ROOT, changes, evaluate, executable
from modules import modules

FOLDERS = {module: folder for folder, module in MODULES.items()}
BELOW = ", abaixo de 90%; o que falta está em reports/coverage.json, em `gaps`"


class CoverageGateTest(unittest.TestCase):
    def test_every_module_of_the_repository_is_measured(self):
        kotlin = {m.relative_to(ROOT).as_posix() for m in modules() if (m / "src/main/kotlin").is_dir()}
        packages = {p.relative_to(ROOT).as_posix() for p in (ROOT / "frontend/packages").iterdir() if p.is_dir()}
        self.assertEqual(set(MODULES.values()), kotlin | packages)
        self.assertLessEqual({"platform/access", "finance/app", "frontend/packages/app"}, set(MODULES.values()))

    def test_the_front_report_names_files_from_the_root(self):
        # O coverage.py e o Sonar procuram o arquivo pelo caminho do relatório; sem esta opção, ele partiria de frontend/.
        config = (ROOT / "frontend/vitest.config.ts").read_text(encoding="utf-8")
        self.assertIn('["lcov", { projectRoot: ".." }]', config)

    def test_the_threshold_is_inclusive_even_for_small_changes(self):
        data = {folder + "Example": {1: [1, 1, 0, 0]} for folder in MODULES}
        path = FOLDERS["frontend/packages/access"] + "Example"
        data[path] = {n: [int(n != 10), 1, 0, 0] for n in range(1, 101)}
        selected = defaultdict(set, {path: set(range(1, 11))})
        self.assertEqual(evaluate(data, selected)[1], [])
        data[path][9][0] = 0
        self.assertEqual(evaluate(data, selected)[1], ["frontend/packages/access/alterado linhas: 8/10" + BELOW])

    def test_one_module_and_its_change(self):
        data = {folder + "Example": {1: [100, 100, 100, 100], 2: [1, 1, 1, 1]} for folder in MODULES}
        target = FOLDERS["platform/access"] + "Example"
        selected = defaultdict(set, {target: {2}})
        data[target][2] = [0, 1, 0, 1]
        self.assertEqual(evaluate(data, selected)[1],
                         ["platform/access/alterado linhas: 0/1" + BELOW, "platform/access/alterado ramos: 0/1" + BELOW])
        data[target][1] = [100, 100, 80, 100]
        self.assertIn("platform/access/total ramos: 80/101" + BELOW, evaluate(data, selected)[1])
        del data[target]
        self.assertIn("Relatório ausente: platform/access", evaluate(data, selected)[1])

    def test_no_report_fails_every_module(self):
        self.assertEqual(evaluate({}, None)[1], ["Relatório ausente: " + module for module in MODULES.values()])

    def test_only_declarations_need_no_report(self):
        self.assertFalse(executable(
            'import type { A } from "./a";\nexport { b } from "./b";\nexport * from "./c";\n\n/** Doc. */\n'
            "export type C = {\n  a: A;\n};\ninterface D {\n  b: string;\n}\n"))
        self.assertTrue(executable("export type A = string;\nexport const b = 1;\n"))
        self.assertTrue(executable("export function a() {\n  return 1;\n}\n"))

    def test_deleted_files_add_no_changed_lines(self):
        diff = "\n".join(["diff --git a/old.kt b/old.kt", "--- a/old.kt", "+++ /dev/null", "@@ -1,2 +0,0 @@",
                          "--- a/new.kt", "+++ b/new.kt", "@@ -0,0 +1,2 @@"])
        with mock.patch.object(subprocess, "check_output", side_effect=[diff, ""]):
            self.assertEqual(dict(changes("base")), {"new.kt": {1, 2}})

    def test_base_must_be_a_ref_not_an_option(self):
        with mock.patch.object(subprocess, "check_output") as git:
            for base in ("--output=/tmp/x", "-p", "a b", "origin/master;rm"):
                with self.assertRaises(SystemExit):
                    changes(base)
            git.assert_not_called()


if __name__ == "__main__":
    unittest.main()

"""O que os workflows, o proxy e os scripts do PowerShell não podem perder sem que ninguém note."""
import os
import re
import subprocess
import unittest

import coverage
from modules import ROOT, modules, present

WORKFLOWS = present(sorted((ROOT / ".github/workflows").glob("*.y*ml")), "workflow")
PINNED = re.compile(r"@[0-9a-f]{40}( |$)")
# O valor de uma chave do YAML, como uma variável de ambiente, e não um comando.
VALUE = re.compile(r"^[\w.-]+: (?!run:)[\w-]+: ")


def lines(pattern):
    """As linhas dos workflows que têm [pattern], como `arquivo: linha`."""
    return [f"{path.name}: {line.strip()}" for path in WORKFLOWS
            for line in path.read_text(encoding="utf-8").splitlines() if re.search(pattern, line)]


class WorkflowTest(unittest.TestCase):
    def test_every_action_is_pinned_by_its_commit(self):
        used = present(lines(r"^\s*(- )?uses:"), "uses: nos workflows")
        self.assertEqual([], [line for line in used if not PINNED.search(line)])

    def test_only_the_scripts_of_the_package_run(self):
        # O npx baixa e executa um pacote fora do package-lock.json.
        self.assertEqual([], lines(r"\bnpx\b"))

    def test_the_text_of_a_pull_request_never_becomes_a_command(self):
        # O repositório é público: a branch, o título e o corpo de um PR são texto de qualquer pessoa, e o `${{ }}` num comando o executa.
        self.assertEqual([], lines(r"\bpull_request_target\b"))
        self.assertEqual([], [line for line in lines(r"\$\{\{[^}]*\bgithub\.(event\.|head_ref)") if not VALUE.search(line)])
        for command in ("a.yml: run: echo ${{ github.head_ref }}", "a.yml: - run: echo ${{ github.head_ref }}", "a.yml: echo ${{ github.head_ref }}"):
            self.assertIsNone(VALUE.search(command))


class ProxyTest(unittest.TestCase):
    def test_the_api_receives_the_address_of_the_connection(self):
        # A prova com o proxy no ar é a da jornada do histórico (frontend/e2e/history.spec.ts).
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        blocks = present([block for block in re.findall(r"location [^{]*\{([^}]*)\}", conf) if "http://api:" in block], "repasse à API")
        for block in blocks:
            self.assertIn("proxy_set_header X-Forwarded-For $remote_addr;", block)


class SonarTest(unittest.TestCase):
    def test_sonar_sees_every_module_and_the_reports_the_build_writes(self):
        # A pasta fora das fontes e o relatório fora do lugar não quebram a análise: só a deixam cega.
        text = (ROOT / "sonar-project.properties").read_text(encoding="utf-8")
        sonar = {key: value for key, _, value in (line.partition("=") for line in text.splitlines() if line.startswith("sonar."))}
        sources = sonar["sonar.sources"].split(",")
        folders = [module.relative_to(ROOT).parts[0] for module in modules()]
        self.assertEqual([], [folder for folder in folders if folder not in sources])
        self.assertEqual([], [folder for folder in sources + sonar["sonar.tests"].split(",") if not (ROOT / folder).is_dir()])
        self.assertEqual(coverage.JACOCO, sonar["sonar.coverage.jacoco.xmlReportPaths"])
        self.assertEqual(coverage.LCOV, sonar["sonar.javascript.lcov.reportPaths"])


class EnvironmentTest(unittest.TestCase):
    def test_a_script_leaves_the_environment_as_it_was(self):
        script = """
            . scripts/common.ps1
            try { Invoke-Isolated { $env:COMPOSE_FILE = 'outro'; $env:FINANCE_NEW = 'x'; $env:FINANCE_GONE = $null; throw 'falha' } } catch {}
            "$env:COMPOSE_FILE|$(Test-Path Env:FINANCE_NEW)|$env:FINANCE_GONE"
        """
        ran = subprocess.run(["pwsh", "-NoProfile", "-Command", script], cwd=ROOT, capture_output=True, text=True, check=True,
                             env={**os.environ, "COMPOSE_FILE": "meu", "FINANCE_GONE": "fica"})
        self.assertEqual("meu|False|fica", ran.stdout.strip())

    def test_every_script_isolates_what_it_changes_and_names_its_compose_file(self):
        for path in present(sorted((ROOT / "scripts").glob("*.ps1")), "script do PowerShell"):
            text = path.read_text(encoding="utf-8")
            # O common.ps1 só define as funções: quem as chama é que escolhe o ambiente.
            if path.name == "common.ps1":
                continue
            with self.subTest(script=path.name):
                before = text.split("Invoke-Isolated {")[0]
                self.assertNotRegex(before, r"\$env:\w+\s*(=|,)", "variável de ambiente fora do Invoke-Isolated")
                if re.search(r"docker compose|Start-Finance", text):
                    self.assertRegex(text, r"\$env:COMPOSE_FILE = \$(Local|Verify)Compose")


if __name__ == "__main__":
    unittest.main()

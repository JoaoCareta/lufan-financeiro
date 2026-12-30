"""O que os workflows, o proxy e os scripts do PowerShell não podem perder sem que ninguém note."""
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import textwrap
import unittest
from fnmatch import fnmatch
from pathlib import Path

import coverage
from deploy_release import SITES
from modules import KOTLIN_MAIN, ROOT, modules, present

WORKFLOWS = present(sorted((ROOT / ".github/workflows").glob("*.y*ml")), "workflow")
PINNED = re.compile(r"@[0-9a-f]{40}( |$)")
# Os que publicam, na ordem. Vêm depois da "Verificação final": ela não os espera.
DEPLOYS = ("merged-release", "staging", "deploy")
PULL_REQUEST = re.compile(r"\$\{\{[^}]*\bgithub\.(event|head_ref)\b")


def lines(pattern):
    """As linhas dos workflows que têm [pattern], como `arquivo: linha`."""
    return [f"{path.name}: {line.strip()}" for path in WORKFLOWS
            for line in path.read_text(encoding="utf-8").splitlines() if re.search(pattern, line)]


def outside_data(workflow):
    """As linhas do [workflow] com dado do PR fora de onde ele é só dado: uma variável de `env:` e o grupo de `concurrency:`. Nas
    outras ele vira código: num `run:`, mas também no `script:` ou em outra entrada de uma action."""
    found, parents = [], []
    for line in workflow.splitlines():
        content = line.lstrip("- ")
        depth = len(line) - len(content)
        above = [(indent, key) for indent, key in parents if indent < depth]
        if PULL_REQUEST.search(line) and not (above and above[-1][1] in ("env:", "concurrency:")):
            found.append(line.strip())
        if content and not content.startswith("#"):
            parents = [*above, (depth, content)]
    return found


class WorkflowTest(unittest.TestCase):
    def test_every_action_is_pinned_by_its_commit(self):
        used = present(lines(r"^\s*(- )?uses:"), "uses: nos workflows")
        self.assertEqual([], [line for line in used if not PINNED.search(line)],
                         "troque a versão pelo SHA do commit dela, com a versão num comentário: `uses: a/b@<SHA> # v1`")

    def test_only_the_scripts_of_the_package_run(self):
        # O npx baixa e executa um pacote fora do package-lock.json.
        self.assertEqual([], lines(r"\bnpx\b"))

    def test_the_text_of_a_pull_request_never_becomes_a_command(self):
        # O repositório é público: a branch, o título e o corpo de um PR são texto de qualquer pessoa, e o `${{ }}` num comando o executa.
        self.assertEqual([], lines(r"\bpull_request_target\b"))
        self.assertEqual([], [line for path in WORKFLOWS for line in outside_data(path.read_text(encoding="utf-8"))])
        for code in ("- run: echo ${{ github.head_ref }}", "- run: |\n    echo ${{ github.event.pull_request.title }}",
                     "- uses: a/script\n  with:\n    script: ${{ github.event.pull_request.body }}",
                     "- with: {script: '${{ toJSON(github.event) }}'}", "- env:\n    A: b\n  run: echo ${{ github.head_ref }}",
                     "- run: |\n    # ${{ github.event.pull_request.body }}"):
            self.assertEqual([code.splitlines()[-1].strip()], outside_data(code))
        for data in ("- env:\n    # Comentário\n    TITLE: ${{ github.event.pull_request.title }}", "concurrency:\n  group: ${{ github.head_ref }}",
                     "cancel-in-progress: ${{ github.event_name == 'push' }}"):
            self.assertEqual([], outside_data(data))

    def test_the_final_check_waits_for_every_job(self):
        # O GitHub exige só a "Verificação final": um job fora do `needs` dela falharia sem barrar o merge.
        jobs = (ROOT / ".github/workflows/verify.yml").read_text(encoding="utf-8").split("\njobs:\n")[1]
        names = present(re.findall(r"^  ([\w-]+):$", jobs, re.M), "job no verify.yml")
        needs = jobs.split("\n  verify:\n")[1].split("needs: [")[1].split("]")[0].split(", ")
        self.assertEqual([], [name for name in names if name not in (*needs, "verify", *DEPLOYS)], "ponha o job no `needs` do `verify`")
        self.assertEqual([], [name for name in needs if name not in names], "o `needs` do `verify` cita um job que não existe")

    def test_the_final_check_only_forgives_the_sonar_that_is_off(self):
        workflow = (ROOT / ".github/workflows/verify.yml").read_text(encoding="utf-8")
        step = workflow.split("- name: Exigir sucesso de todos os jobs\n")[1]
        # A mesma condição liga o job e o cobra: se uma aceitasse um valor da variável que a outra recusa, o Sonar falharia sem barrar.
        condition = "vars.SONAR_ENABLED == 'true'"
        self.assertIn(f"\n    if: {condition}\n", workflow.split("\n  sonar:\n")[1].split("steps:")[0])
        self.assertIn(f"SONAR: ${{{{ {condition} }}}}\n", step)
        script = textwrap.dedent(re.search(r"run: \|\n((?: {10}.*\n)+)", step)[1])

        def ending(sonar_is_on, **results):
            jobs = {name: {"result": result, "outputs": {}} for name, result in {"e2e": "success", "sonar": "success", **results}.items()}
            return subprocess.run([sys.executable, "-c", script], capture_output=True, encoding="utf-8", check=False,
                                  env={**os.environ, "NEEDS": json.dumps(jobs), "SONAR": sonar_is_on})

        self.assertEqual(0, ending("false", sonar="skipped").returncode)
        self.assertEqual(0, ending("true").returncode)
        for result in ("failure", "cancelled", "skipped"):
            for sonar_is_on, job in (("false", "e2e"), ("true", "e2e"), ("true", "sonar")):
                with self.subTest(sonar=sonar_is_on, job=job, result=result):
                    refused = ending(sonar_is_on, **{"sonar": "skipped" if sonar_is_on == "false" else "success", job: result})
                    self.assertEqual((1, f"{job}: {result}"), (refused.returncode, refused.stderr.strip()))


def job(name):
    """O texto do job [name] do verify.yml."""
    workflow = (ROOT / ".github/workflows/verify.yml").read_text(encoding="utf-8")
    return re.search(rf"^  {name}:\n((?:(?:    .*)?\n)+)", workflow + "\n", re.M)[1]


def runs(name, facts):
    """Se o GitHub roda o job [name] com estes [facts], um por `contexto.campo`. Sem valor, o campo é um texto vazio, como lá."""
    clauses = re.search(r"^    if: (.+)$", job(name), re.M)[1].split(" && ")
    # O `!cancelled()` tira o success() implícito, que um job pulado lá atrás (o Sonar desligado) tornaria falso em toda a cadeia.
    clauses.remove("!cancelled()")
    return all(facts.get(field, "") == value for field, value in (re.fullmatch(r"([\w.-]+) == '([^']*)'", clause).groups() for clause in clauses))


class DeployTest(unittest.TestCase):
    READY = {"vars.DEPLOY_ENABLED": "true", "github.event_name": "push", "needs.verify.result": "success",
             "needs.merged-release.outputs.merged": "true", "needs.staging.result": "success"}

    def test_nothing_is_deployed_without_the_variable(self):
        for name in DEPLOYS:
            self.assertTrue(runs(name, self.READY), name)
            for value in ("", "false", "1"):
                self.assertFalse(runs(name, {**self.READY, "vars.DEPLOY_ENABLED": value}), name)

    def test_each_job_waits_for_the_success_of_the_one_before(self):
        for name, field, values in (("merged-release", "github.event_name", ("pull_request", "workflow_dispatch")),
                                    ("merged-release", "needs.verify.result", ("failure", "skipped", "cancelled")),
                                    ("staging", "needs.merged-release.outputs.merged", ("", "false")),
                                    ("deploy", "needs.staging.result", ("failure", "skipped", "cancelled"))):
            for value in values:
                with self.subTest(job=name, field=field, value=value):
                    self.assertFalse(runs(name, {**self.READY, field: value}))
            if field.startswith("needs."):
                self.assertIn(f"    needs: {field.split('.')[1]}\n", job(name))

    def test_each_site_receives_its_own_package_in_its_own_environment(self):
        for name, site in (("staging", "staging"), ("deploy", "production")):
            with self.subTest(job=name):
                text = job(name)
                self.assertIn(f"    environment:\n      name: {site}\n      url: {SITES[site].origin}/\n", text)
                # Um deploy por vez, e quem espera não perde a vez para o seguinte.
                self.assertIn(f"    concurrency:\n      group: {SITES[site].package}\n      queue: max\n", text)
                self.assertIn(f"{{name: '{SITES[site].package}-${{{{ github.run_attempt }}}}', path: ", text)
                self.assertIn(f"run: python scripts/public_release.py {site}\n", text)

    def test_production_receives_the_package_approved_in_staging(self):
        text = job("deploy")
        # A conferência vem antes de o pacote aparecer para o servidor.
        self.assertLess(text.index('public_release.py staging --still-serves "$STAGED_PROOF"'), text.index("actions/upload-artifact@"))
        self.assertIn("{artifact-ids: '${{ needs.staging.outputs.artifact }}', merge-multiple: true, path: package}", text)
        self.assertNotIn("package_release.py", text)

    def test_an_execution_that_waits_for_approval_does_not_hold_the_next_merge(self):
        workflow = (ROOT / ".github/workflows/verify.yml").read_text(encoding="utf-8")
        self.assertIn("\nconcurrency:\n  group: verify-${{ github.event.pull_request.number || github.run_id }}\n", workflow)


def posix_shell():
    """O `sh` do sistema ou, no Windows, o que vem com o Git, que nem sempre está no PATH."""
    git = subprocess.run(["git", "--exec-path"], capture_output=True, encoding="utf-8", check=True).stdout.strip()
    return shutil.which("sh") or str(Path(git).parents[2] / "bin/sh.exe")


def login_source(origin):
    """O que o infra/login-origin.sh entrega ao nginx com [origin] no LOGIN_ORIGIN; sem ela, a variável nem existe."""
    environment = {name: value for name, value in os.environ.items() if name != "LOGIN_ORIGIN"}
    return subprocess.run([posix_shell(), "infra/login-origin.sh", "printenv", "LOGIN_SOURCE"], cwd=ROOT, capture_output=True,
                          encoding="utf-8", check=False, env=environment | ({} if origin is None else {"LOGIN_ORIGIN": origin}))


class ProxyTest(unittest.TestCase):
    def test_the_page_only_talks_to_itself_and_to_the_declared_login(self):
        # A prova com a página no ar é a da jornada do login em outro endereço (frontend/e2e/access.spec.ts).
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        self.assertIn("connect-src 'self'${LOGIN_SOURCE};", conf)
        for origin, source in ((None, ""), ("", ""), ("https://login.exemplo.com", " https://login.exemplo.com"),
                               ("http://127.0.0.1:18091", " http://127.0.0.1:18091"), ("http://localhost:18090", " http://localhost:18090"),
                               ("https://127.0.0.1", " https://127.0.0.1")):
            with self.subTest(origin=origin):
                ran = login_source(origin)
                self.assertEqual((0, source), (ran.returncode, ran.stdout.rstrip("\r\n")), ran.stderr)

    def test_the_page_does_not_start_with_a_login_that_is_not_an_origin(self):
        for origin in ("*", "https:", "https://*", "https://*.exemplo.com", "login.exemplo.com", "https://login.exemplo.com/",
                       "https://login.exemplo.com/auth", "https://login.exemplo.com https://outro.exemplo", "https://login.exemplo.com; script-src *",
                       "https://login.exemplo.com\nhttps://outro.exemplo", "https://login.exemplo.com\n", 'https://login.exemplo.com"',
                       "https://pessoa@login.exemplo.com", "https://login.exemplo.com:porta", "https://login..exemplo.com", "https://-login.exemplo.com",
                       "ftp://login.exemplo.com", "'unsafe-inline'", " ",
                       # Sem o TLS, só a própria máquina: em qualquer outro endereço o login passaria aberto pela rede.
                       "http://login.exemplo.com", "http://192.168.0.10:8080", "http://localhost.exemplo.com", "http://127.0.0.1.exemplo.com",
                       "http://127.0.0.10", "http://127a0b0c1"):
            with self.subTest(origin=origin):
                ran = login_source(origin)
                self.assertEqual((1, ""), (ran.returncode, ran.stdout))
                self.assertIn("LOGIN_ORIGIN", ran.stderr)

    def test_the_api_receives_the_address_of_the_connection(self):
        # A prova com o proxy no ar é a da jornada do histórico (frontend/e2e/history.spec.ts).
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        blocks = present([block for block in re.findall(r"location [^{]*\{([^}]*)\}", conf) if "http://api:" in block], "repasse à API")
        for block in blocks:
            self.assertIn("proxy_set_header X-Forwarded-For $remote_addr;", block)

    def test_the_login_out_of_reach_has_a_page_of_its_own(self):
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        login = next(block for block in re.findall(r"location [^{]*\{([^}]*)\}", conf) if "http://identity:" in block)
        page = re.search(r"error_page 502 503 504 /([\w-]+\.html);", login)
        self.assertIsNotNone(page, "o login fora do ar mostraria o erro do nginx")
        # O Vite só leva ao dist a página que o vite.config.ts cita.
        self.assertIn(f'"{page[1]}"', (ROOT / "frontend/vite.config.ts").read_text(encoding="utf-8"))
        self.assertIn("Login indisponível", (ROOT / "frontend" / page[1]).read_text(encoding="utf-8"))


class RealmTest(unittest.TestCase):
    def test_the_login_only_comes_back_to_the_root_and_the_directory_reaches_the_admin_api(self):
        # A tela guarda a rota e volta sempre à raiz: um curinga aqui aceitaria um retorno que ela nunca pede.
        realm = json.loads((ROOT / "infra/realm.json").read_text(encoding="utf-8"))
        web, directory = realm["clients"]
        # Só a página fala com o login pelo navegador: um "+" ou um curinga aqui abriria o CORS a outra origem.
        self.assertEqual(["${WEB_ORIGIN}"], web["webOrigins"])
        self.assertEqual((["${WEB_ORIGIN}/"], "${WEB_ORIGIN}/"), (web["redirectUris"], web["attributes"]["post.logout.redirect.uris"]))
        # Sem o escopo, o Keycloak recusa com 401 o cadastro de pessoas. A lista troca a de fábrica: os outros dois dão ao token quem ele é e os papéis.
        self.assertEqual(["basic", "roles", "kc-admin-api"], directory["defaultClientScopes"])

    def test_only_the_system_changes_the_login_and_the_email(self):
        # O que a pessoa trocasse no Keycloak o sistema não saberia, e a próxima edição do cadastro devolveria o valor antigo.
        realm = json.loads((ROOT / "infra/realm.json").read_text(encoding="utf-8"))
        provider, = realm["components"]["org.keycloak.userprofile.UserProfileProvider"]
        profile = json.loads(provider["config"]["kc.user.profile.config"][0])
        edits = {attribute["name"]: attribute["permissions"]["edit"] for attribute in profile["attributes"]}
        self.assertEqual({"username": ["admin"], "email": ["admin"]}, {name: edits[name] for name in ("username", "email")})


class SonarTest(unittest.TestCase):
    def test_sonar_sees_every_module_and_the_reports_the_build_writes(self):
        # A pasta fora das fontes e o relatório fora do lugar não quebram a análise: só a deixam cega.
        text = (ROOT / "sonar-project.properties").read_text(encoding="utf-8")
        sonar = {key: value for key, _, value in (line.partition("=") for line in text.splitlines() if line.startswith("sonar."))}
        sources = sonar["sonar.sources"].split(",")
        folders = [module.relative_to(ROOT).parts[0] for module in modules()]
        self.assertEqual([], [folder for folder in folders if folder not in sources])
        tests = sonar["sonar.tests"].split(",")
        self.assertEqual([], [folder for folder in sources + tests if not (ROOT / folder).is_dir()])
        files = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard", "frontend/*.spec.ts", "frontend/*.test.ts",
                                "frontend/*.test.tsx"], cwd=ROOT, capture_output=True, encoding="utf-8", check=True).stdout.splitlines()
        folders = sorted({"/".join(file.split("/")[:2]) for file in present(files, "teste do front")})
        self.assertEqual([], [folder for folder in folders if folder not in tests])
        self.assertEqual([], [folder for folder in folders if f"{folder}/**" not in sonar["sonar.test.inclusions"].split(",")])
        self.assertEqual(coverage.JACOCO, sonar["sonar.coverage.jacoco.xmlReportPaths"])
        self.assertEqual(coverage.LCOV, sonar["sonar.javascript.lcov.reportPaths"])


CONVENTIONS = ROOT / "build-logic/src/main/kotlin"


def runs_pitest(script):
    """Se o build.gradle.kts [script] aplica o Pitest, direto ou pela convenção que ele usa."""
    plugins = re.findall(r'\bid\("([\w.]+)"\)', script)
    conventions = [path for plugin in plugins if (path := CONVENTIONS / f"{plugin}.gradle.kts").is_file()]
    return "info.solidsoft.pitest" in plugins or any(runs_pitest(path.read_text(encoding="utf-8")) for path in conventions)


def mutated_packages(frontend):
    """Os pacotes de [frontend] que o mutation.mjs mede."""
    return subprocess.run(["node", ROOT / "frontend/mutation.mjs", "--list"], cwd=frontend, capture_output=True, text=True,
                          check=True).stdout.split()


class RefusalTest(unittest.TestCase):
    def test_every_refusal_says_what_to_fix(self):
        # As mensagens que só aparecem quando o portão reprova, e por isso nenhum outro teste lê.
        for path, message in [
            # Sem isto, a tela e o log do CI trazem só `AssertionFailedError at BoundariesTest.kt:113`, e não o que a regra acusou.
            ("build-logic/src/main/kotlin/finance.kotlin.gradle.kts", "testLogging.exceptionFormat = TestExceptionFormat.FULL"),
            # O Flyway sugere o `repair`, que esconde a diferença entre os bancos.
            ("scripts/upgrade.ps1", "devolva o arquivo como estava e ponha a correção numa migração nova"),
            ("frontend/e2e/portrait.spec.ts", "./scripts/verify.ps1 -Stage Portraits -Update"),
            ("finance/app/src/test/kotlin/finance/portrait/Contracts.kt", "./scripts/verify.ps1 -Stage Portraits -Update"),
        ]:
            with self.subTest(path=path):
                self.assertIn(message, (ROOT / path).read_text(encoding="utf-8"))


class MutationTest(unittest.TestCase):
    """O módulo ou o pacote que a mutação da noite não alcança não reprova nela: ninguém notaria a regra sem medida."""

    def test_the_nightly_run_leaves_nothing_out(self):
        # Sem o --continue, o primeiro módulo abaixo do piso deixaria os seguintes sem medida.
        self.assertEqual(["mutation.yml: - run: ./gradlew pitest --continue -PmutationThreshold=90",
                          "mutation.yml: - run: npm run mutation"], lines(r"gradlew pitest|npm run mutation"))

    def test_every_rule_of_the_back_end_is_mutated(self):
        targets = re.search(r'"pitTargets", listOf\((.*?)\)', (CONVENTIONS / "finance.kotlin.gradle.kts").read_text(encoding="utf-8"))[1]
        targets = re.findall(r'"([^"]+)"', targets)
        rules = [(module, path.relative_to(module / KOTLIN_MAIN)) for module in modules() for path in (module / KOTLIN_MAIN).rglob("*.kt")
                 if {"domain", "kernel"} & set(path.parent.parts)]
        missed = [f"{module.name}: {path.as_posix()}" for module, path in present(rules, "arquivo de domínio ou do kernel")
                  if not (runs_pitest((module / "build.gradle.kts").read_text(encoding="utf-8"))
                          and any(fnmatch(".".join(path.with_suffix("").parts), target) for target in targets))]
        self.assertEqual([], missed)
        self.assertTrue(runs_pitest('plugins { id("finance.spring") }'))
        self.assertFalse(runs_pitest('plugins { id("org.jetbrains.kotlin.jvm") }'))

    def test_every_package_of_the_front_end_is_mutated(self):
        packages = sorted(path.parent.name for path in (ROOT / "frontend/packages").glob("*/package.json"))
        self.assertEqual(present(packages, "pacote do front"), mutated_packages(ROOT / "frontend"))
        with tempfile.TemporaryDirectory() as folder:
            for source in ("app/src", "measured/src/domain", "forgotten/src/rules"):
                (Path(folder) / "packages" / source).mkdir(parents=True)
            self.assertEqual(["app", "measured"], mutated_packages(folder))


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

    def test_the_registration_of_a_client_is_proven_with_the_real_login_and_database(self):
        text = (ROOT / "scripts/verify.ps1").read_text(encoding="utf-8")
        stage = re.search(r"if \(\$Stage -in 'All','Operations'\) \{\n(?: {12}.*\n)*? {12}Invoke-Browser 'operations'", text)
        steps = [line.strip() for line in stage[0].splitlines()] if stage else []
        # Depois do ambiente no ar e antes do Playwright, que refaz o banco.
        self.assertIn("python scripts/check_onboarding.py", steps)
        self.assertGreater(steps.index("python scripts/check_onboarding.py"), steps.index("if ($Stage -eq 'Operations') { Start-Screens }"))
        # A porta do login é fixa: nos outros estágios, impediria duas verificações na mesma máquina.
        self.assertNotIn("ports:", (ROOT / "infra/compose.verify.yaml").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()

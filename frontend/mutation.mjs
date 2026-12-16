// Stryker por pacote: cada pacote com `src/domain` e o `app`, pelos módulos sem tela (`src/*.ts`), é medido sozinho e reprova
// abaixo do piso de 90% (`thresholds.break` do stryker.config.json), como o Pitest por módulo. `npm run mutation -- access`
// mede só os pacotes citados, e com `--list` só diz quais mediria. O relatório de cada pacote fica em
// reports/mutation/<pacote>.{html,json}.
import { spawnSync } from "node:child_process";
import { existsSync, readdirSync, renameSync } from "node:fs";

const list = process.argv[2] === "--list";
const chosen = list ? [] : process.argv.slice(2);
const logic = (name) => (name === "app" ? "src/*.ts" : "src/domain/**/*.ts");
const packages = readdirSync("packages").filter(
  (name) =>
    (name === "app" || existsSync(`packages/${name}/src/domain`)) && (chosen.length === 0 || chosen.includes(name)),
);
if (list) {
  console.log(packages.join("\n"));
  process.exit();
}
// Pelo shell, porque o stryker de node_modules/.bin é um .cmd no Windows; as aspas impedem o shell de expandir o glob.
const failed = packages.filter((name) => {
  // Fora do CI a máquina é dividida com outros trabalhos: dois processos bastam.
  const run = spawnSync(`stryker run --mutate "packages/${name}/${logic(name)}"${process.env.CI ? "" : " -c 2"}`, {
    stdio: "inherit",
    shell: true,
  });
  for (const extension of ["html", "json"]) {
    const report = `../reports/mutation/ui.${extension}`;
    if (existsSync(report)) renameSync(report, `../reports/mutation/${name}.${extension}`);
  }
  return run.status !== 0;
});
if (failed.length > 0) {
  console.error(`Stryker abaixo do piso ou com erro: ${failed.join(", ")}`);
  process.exit(1);
}

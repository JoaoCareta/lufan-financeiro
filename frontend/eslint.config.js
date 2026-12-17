import js from "@eslint/js";
import globals from "globals";
import reactHooks from "eslint-plugin-react-hooks";
import sonarjs from "eslint-plugin-sonarjs";
import tseslint from "typescript-eslint";
import factoryWords from "./factory-words.json" with { type: "json" };

// As fronteiras entre contextos não são regra de lint: cada pacote de packages/ exporta só o index.ts, e o
// tests/package-graph.test.ts confere a dependência declarada contra a importada (D1 a D5).
// Nome de campo que guarda dinheiro ou taxa: a conta com ele (BigInt, arredondamento) mora nos helpers de @finance/shared.
// O `undefined` não é multa.
const MONEY_NAME =
  "/cents|amount|balance|price|cost|fee|rate|total|payment|tax|interest|discount|principal|(?<!de)fine/i";
const MONEY_MESSAGE = "Conta de dinheiro só nos helpers de @finance/shared.";
const MONEY_TEXT = "Dinheiro se formata com @finance/shared.";
// Um valor de dinheiro pelo nome: `amount`, `line.amount` ou `line?.amount`.
const MONEY =
  `:matches(Identifier[name=${MONEY_NAME}], MemberExpression[property.name=${MONEY_NAME}], ` +
  `ChainExpression[expression.property.name=${MONEY_NAME}])`;
// Conta entre dois valores; um texto de um lado faz da expressão uma concatenação.
const ARITHMETIC =
  ":matches(BinaryExpression[operator=/^[-+*/%]$/], AssignmentExpression[operator=/^[-+*/%]=$/])" +
  "[left.value!=type(string)][right.value!=type(string)]";
// Dinheiro virando número: `Number(x)`, `BigInt(x)`, `parseFloat(x)` e `parseInt(x)` (também como `Number.parse…`) e `+x`.
const TO_NUMBER =
  ":matches(CallExpression[callee.name=/^(BigInt|Number|parseFloat|parseInt)$/], " +
  "CallExpression[callee.property.name=/^parse(Float|Int)$/], UnaryExpression[operator='+'])";

// Palavra inteira da fábrica ou do sistema de origem num nome, no singular ou no plural: `stockId`, `overStock` e `STOCK_ID`,
// e não `stockholder`. A lista é a mesma da regra `neutralVocabulary`, que confere o Kotlin, o SQL e o CSS.
const anyOf = (words) => `(?:${words.join("|")})`;
const FACTORY_NAME =
  `/(?:(?<![A-Za-z])${anyOf(factoryWords)}|${anyOf(factoryWords.map((word) => word[0].toUpperCase() + word.slice(1)))})s?(?![a-z])` +
  `|(?<![A-Z])${anyOf(factoryWords).toUpperCase()}S?(?![a-z]|[A-Z](?![a-z]))/`;
const NEUTRAL_VOCABULARY = [
  `:matches(Identifier, JSXIdentifier, PrivateIdentifier)[name=${FACTORY_NAME}]`,
  `Literal.source[value=${FACTORY_NAME}]`,
].map((selector) => ({ selector, message: "Nome da fábrica ou do sistema de origem." }));

/** Os globais com porta própria, pelo nome solto ou por `window`, `globalThis` e `self`. */
const DOORS = [
  { name: "fetch", message: "Use shared/api/http.ts." },
  { name: "sessionStorage", message: "Use shared/commands." },
  { name: "localStorage", message: "Use app/companyPreference.ts." },
];

export default tseslint.config(
  { ignores: ["dist", "coverage", "node_modules", "test-results", "packages/shared/src/api/schema.d.ts"] },
  // Nenhum comentário cala uma regra: a correção mora no código, não num eslint-disable.
  { linterOptions: { noInlineConfig: true, reportUnusedDisableDirectives: "error" } },
  js.configs.recommended,
  ...tseslint.configs.strict,
  // As mesmas regras do SonarCloud no código de produção: o smell aparece no Fast, não depois do merge.
  // Testes ficam de fora (o Sonar aplica outro conjunto a eles); o CI ainda barra issue nova no PR.
  { ...sonarjs.configs.recommended, files: ["packages/*/src/**/*.{ts,tsx}"] },
  {
    files: ["**/*.{ts,tsx}"],
    languageOptions: { globals: { ...globals.browser } },
    plugins: { "react-hooks": reactHooks },
    rules: {
      ...reactHooks.configs.recommended.rules,
      "@typescript-eslint/no-non-null-assertion": "error",
      "max-lines": ["error", { max: 200, skipBlankLines: true, skipComments: true }],
      "max-lines-per-function": ["error", { max: 120, skipBlankLines: true, skipComments: true }],
      "max-params": ["error", 4],
      complexity: ["error", 12],
    },
  },
  {
    // Regras que dependem dos tipos, iguais às que o SonarCloud aplica (typescript:S6582).
    files: ["packages/*/src/**/*.{ts,tsx}"],
    languageOptions: { parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname } },
    rules: {
      "@typescript-eslint/prefer-optional-chain": "error",
      // Com tipos, estas regras do sonarjs passam a rodar, mas o perfil do SonarCloud não as aplica aqui.
      "sonarjs/deprecation": "off",
      "sonarjs/different-types-comparison": "off",
      "sonarjs/function-return-type": "off",
    },
  },
  {
    files: ["packages/*/src/**/*.{ts,tsx}"],
    ignores: ["packages/shared/src/api/**"],
    rules: {
      "no-restricted-globals": ["error", ...DOORS],
      "no-restricted-properties": [
        "error",
        ...["window", "globalThis", "self"].flatMap((object) =>
          DOORS.map(({ name, message }) => ({ object, property: name, message })),
        ),
      ],
    },
  },
  {
    files: ["packages/shared/src/commands/**", "packages/app/src/companyPreference.ts"],
    rules: { "no-restricted-globals": "off", "no-restricted-properties": "off" },
  },
  {
    // Limites com nome: só 0, 1, -1 e 100 aparecem soltos.
    files: ["packages/*/src/**/*.{ts,tsx}"],
    rules: {
      "@typescript-eslint/no-magic-numbers": [
        "error",
        {
          ignore: [0, 1, -1, 100, "0n", "1n", "-1n", "100n"],
          ignoreArrayIndexes: true,
          ignoreDefaultValues: true,
          ignoreClassFieldInitialValues: true,
          ignoreEnums: true,
          ignoreNumericLiteralTypes: true,
          ignoreReadonlyClassProperties: true,
          ignoreTypeIndexes: true,
        },
      ],
    },
  },
  { files: ["packages/*/src/**/*.{ts,tsx}"], rules: { "no-restricted-syntax": ["error", ...NEUTRAL_VOCABULARY] } },
  {
    // Dinheiro e percentual se formatam e se calculam só em @finance/shared. O vocabulário entra de novo: esta lista substitui a de cima.
    files: ["packages/*/src/**/*.{ts,tsx}"],
    ignores: ["packages/shared/src/**"],
    rules: {
      "no-restricted-syntax": [
        "error",
        ...NEUTRAL_VOCABULARY,
        {
          selector:
            "NewExpression[callee.property.name='NumberFormat'] Property[key.name='style'][value.value=/^(currency|percent)$/]",
          message: "Dinheiro e percentual se formatam com @finance/shared.",
        },
        { selector: `${TO_NUMBER} > ${MONEY}`, message: MONEY_MESSAGE },
        { selector: "CallExpression[callee.object.name='Math'][callee.property.name='round']", message: MONEY_MESSAGE },
        // Soma, desconto e conversão de dinheiro: o texto concatenado ("&direct=" + minorUnits(...)) não é conta.
        { selector: `${ARITHMETIC} > CallExpression[callee.name='minorUnits']`, message: MONEY_MESSAGE },
        { selector: `${ARITHMETIC} > ${MONEY}`, message: MONEY_MESSAGE },
        { selector: "CallExpression[callee.property.name='toFixed']", message: MONEY_MESSAGE },
        // "R$ " seguido de um valor é dinheiro formatado à mão; o rótulo "Valor (R$)" não é.
        { selector: "BinaryExpression[operator='+'] > Literal[value=/R[$] *$/]", message: MONEY_TEXT },
        { selector: "TemplateElement[value.raw=/R[$] *$/]", message: MONEY_TEXT },
        {
          selector: "MemberExpression[property.name='toLocaleString'] > BinaryExpression:has(Literal[value=100])",
          message: "Percentual se formata com @finance/shared.",
        },
      ],
    },
  },
  {
    files: ["*.mjs"],
    languageOptions: { globals: { ...globals.node } },
  },
  {
    files: ["tests/**", "e2e/**", "operations/**"],
    languageOptions: { globals: { ...globals.browser, ...globals.node } },
    rules: {
      // Cenários de teste são roteiros lineares: tamanho e ramos acompanham a história contada.
      "max-lines": "off",
      "max-lines-per-function": "off",
      "max-params": "off",
      complexity: "off",
      "@typescript-eslint/no-explicit-any": "off",
    },
  },
);

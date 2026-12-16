import { defineConfig } from "@playwright/test";
import config from "./playwright.config";

// A partir desta pasta, o relatório diz `operations/parties.spec.ts`, e o inventário não a confunde com a jornada de mesmo nome.
export default defineConfig(config, { testDir: ".", testMatch: "operations/*.spec.ts" });

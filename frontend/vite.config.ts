import { defineConfig } from "vite";

/** Duas páginas: o sistema e o aviso que o proxy mostra quando o login não responde. */
export default defineConfig({ build: { rolldownOptions: { input: ["index.html", "login-indisponivel.html"] } } });

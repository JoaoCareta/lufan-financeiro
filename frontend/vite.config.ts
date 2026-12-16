import { defineConfig } from "vite";

/**
 * Duas páginas: o sistema e o aviso que o proxy mostra quando o login não responde. O estilo sai num arquivo só, na ordem em que
 * o `main.tsx` o importa: dividido, o `base.css`, que as duas usam, viria depois do das telas e venceria o delas.
 */
export default defineConfig({
  build: { cssCodeSplit: false, rolldownOptions: { input: ["index.html", "login-indisponivel.html"] } },
});

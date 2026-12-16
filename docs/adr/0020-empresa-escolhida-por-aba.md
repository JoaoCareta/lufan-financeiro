# 0020: A empresa escolhida vale para a aba do navegador

Data: 16/12/2026. Situação: aceita.

## Contexto

Quem cuida de duas empresas abre uma em cada aba. Se a escolha fosse do navegador inteiro, trocar a empresa numa aba mudaria a outra no próximo carregamento, e um lançamento iria para a empresa errada com a tela dizendo o contrário.

## Decisão

- A empresa aberta fica no `sessionStorage`, que é de cada aba: recarregar não troca de empresa.
- A última escolhida fica também no `localStorage`, e só serve para a aba nova, que ainda não tem a sua.
- O navegador guarda só o id, um por conta. Ele só vale se o servidor ainda listar aquela empresa para a pessoa; um valor adulterado não abre nada.
- Trocar de empresa em outra aba não mexe nesta, nem apaga o que foi digitado aqui.
- A leitura e a gravação ficam em `frontend/packages/app/src/companyPreference.ts`. O lint recusa o armazenamento do navegador nas telas.

## Consequências

- Duas empresas lado a lado funcionam, cada uma na sua aba.
- O endereço da página não diz a empresa: mandar o link a um colega abre a empresa dele, e não a sua.

Quem mantém: `frontend/tests/account-context.test.tsx` e `frontend/tests/lint-rules.test.ts`.

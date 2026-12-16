# 0014: A validação do navegador é só apoio: a frase da recusa é da tela

Data: 15/12/2026. Situação: aceita.

## Contexto

Os atributos `required`, `min`, `max` e `pattern` ajudam a digitar, mas a bolha do navegador fala a língua do sistema operacional, não diz o nome do campo, some sozinha e não marca o campo para quem usa leitor de tela. O `maxlength` é pior: corta o texto colado sem avisar.

## Decisão

- Os atributos que ajudam a digitar ficam. Quando o navegador barra o envio e a tela sabe o motivo, ela cala a bolha, mostra a frase com o nome do campo, marca o campo com `aria-invalid` e leva o foco até ele.
- As frases saem de um lugar só: `boundsRefusal`, `decimalRefusal` e `textRefusal`, em `frontend/packages/shared/src/ui/entryValues.ts`. O `EntryForm`, a peça comum dos formulários, já as usa.
- O texto longo não usa `maxlength`: a tela recusa e diz o limite e o tamanho que ele tem.
- A API confere tudo de novo. A tela só poupa a viagem.

## Consequências

- A recusa é a mesma em qualquer navegador e é lida em voz alta.
- Quando a tela não conhece o motivo, a bolha do navegador ainda aparece: é melhor do que nenhum aviso.

Quem mantém: `frontend/tests/entry-form.test.tsx`.

# 0002: A interface que um contexto pede a outro fica na `api` de quem pede

Data: 15/12/2026. Situação: aceita.

## Contexto

Dois contextos às vezes precisam um do outro. Se cada um importar a `api` do outro, forma-se um círculo, e nenhum dos dois compila nem muda sozinho.

## Decisão

Uma interface entre módulos se chama **porta**: quem a declara diz o que precisa ou oferece, e quem a implementa fica escondido. Há dois tipos:

- **O dono oferece.** Quem tem o dado publica a interface na própria `api` e a implementa. O Acesso publica assim `Authorizer`, `CompanyDirectory`, `CompanyLock` e `OperationAudit`.
- **O consumidor pede** (em inglês, SPI). Quando o dono do dado já depende do consumidor, é o consumidor que declara a interface, e o dono a implementa. A dependência continua apontando para um lado só. A plataforma já trabalha assim: `platform/web` declara `TrustedIssuers` (quais emissores de login valem) e `DirectoryStatus` (se o diretório está configurado), e o Acesso implementa as duas. O Acesso, por sua vez, declara `RecordNames` (o nome dos registros que o histórico cita), e cada contexto que audita uma operação a implementa.

A interface pedida usa só tipos do consumidor e do kernel, e a documentação dela diz o que quem implementa precisa responder.

## Consequências

- O grafo de contextos não tem ciclos, e a troca de uma assinatura quebra na compilação, não em produção.
- Para achar a implementação de uma interface pedida é preciso procurar quem a implementa: ela não está no módulo que a declara.

Quem mantém: `BoundariesTest` (`contextsHaveNoCycles`, `contextsSeeEachOtherOnlyThroughTheirApi`) e `PortContractTest`, que exercita cada interface publicada contra a implementação real.

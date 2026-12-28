# ADR-003 — Reentrega, idempotência e o que a "DLQ vazia" prova

> Escrito em 2026-12-22, com as medições do bloco B3 desta fase.

- **Status:** Aceita (2026-12-22)
- **Decisores:** dono do projeto, com análise e medições do assistente de IA
- **Relacionados:** [ADR-001 — `identity` como módulo](ADR-001-identity-como-modulo.md) ·
  [ADR-002 — JWT RS256 e as chaves](ADR-002-jwt-rs256-e-chaves.md) ·
  [`catalogo-de-mensagens.md`](../catalogo-de-mensagens.md) ·
  `PLAN-FASE5.md` §5.3 (máquina de estados), §8.1 (a prova do RF2) — documento de planejamento, **não
  versionado neste repositório**

## Contexto

O RF2 do edital pede que o sistema **não perca requisição em pico**. A frase é curta e esconde a
pergunta difícil: *não perder* significa o quê, exatamente, quando o worker pode morrer a qualquer
instante?

O `video-processor` executa uma sequência que não é atômica: lê a mensagem, baixa o vídeo, roda o
ffmpeg, monta o zip, envia o zip ao storage, publica o resultado e só então confirma a mensagem. Há um
ponto de morte entre cada par desses passos, e eles **não falham do mesmo jeito**:

- morrer **antes** de enviar o zip custa trabalho, e nada mais;
- morrer **depois** de enviar o zip e **antes** de publicar faz a reentrega produzir um **segundo**
  objeto, se a chave depender de algo que muda entre tentativas;
- morrer **depois** de publicar e **antes** do `basicAck` faz o resultado chegar **duas vezes**;
- e o pior de todos, que não parece falha nenhuma: **confirmar a mensagem antes de o broker confirmar
  a publicação**. Aí a entrega sai da fila e a publicação que ninguém confirmou pode nunca ter
  existido. O vídeo fica em `QUEUED` ou `PROCESSING` **para sempre** — sem reentrega, sem DLQ e sem o
  e-mail do RF5.

Este ADR registra como cada um desses pontos foi fechado, e — igualmente importante — **o que a prova
do bloco não prova**.

## Decisão

**1. O `basicAck` vem depois do confirm do broker, nunca antes.** O canal do worker usa
`confirmSelect`, e `ackAfterConfirms` espera `waitForConfirmsOrDie(PT5S)` antes de confirmar a
entrega. "Publiquei" sem confirm quer dizer apenas "escrevi no socket".

**2. O worker nunca apaga nada que leu no object storage.** O gateway de storage não tem método de
remoção: se a reentrega não encontrar o vídeo de entrada, ela falha para sempre, e uma falha permanente
causada por uma limpeza é indistinguível de um defeito de processamento. O **workspace local** é outra
coisa — temporário, descartado num `finally` a cada passada, e reconstruído do storage na reentrega.

**3. A idempotência tem duas metades, e as duas são necessárias.** A chave do zip é **determinística**
— `zips/{ownerId}/{videoId}/frames.zip`, por `videoId` e nunca por nome de arquivo —, então reprocessar
**sobrescreve o mesmo objeto** em vez de criar um segundo. E o `video-api` deduplica por `messageId`
num **inbox**, na mesma transação do efeito.

Isso resolve *mensagem repetida*. **Não resolve *mensagem fora de ordem***, que o anel de retry torna
possível: um `video.processed` pode chegar **depois** de um `video.failed`. A segunda metade é a
**guarda de transição no domínio** — estado terminal nunca transiciona.

**4. Há dois contadores de tentativa, porque as três filas não rejeitam do mesmo jeito.** Este é o
ponto que mais parece duplicação e menos é:

| rede | como a mensagem volta | contador |
|---|---|---|
| `video.submitted` | o worker faz `basicReject(tag, false)` e o DLX encaminha | **`x-death`**, filtrado por `reason == "rejected"` **e** pelo nome da fila |
| `video.results` · `video.failed.notifications` | a republicação é **explícita**: `basicPublish` na fila de retry e `basicAck` na original | **header próprio** |

A razão é mecânica, e o detalhe importa porque é fácil enunciá-lo errado: o `x-death` registra uma
entrada por motivo de morte — `"expired"` inclusive —, mas a entrada **`"rejected"`** só existe onde
houve `basicReject`. É esse o contador que serve de tentativa, e por isso ele é filtrado por `reason`
**e** por fila. Nas duas redes de resultado a volta é pelo **TTL**, que produz `"expired"`: copiar o
contador do worker para elas daria um contador **preso em 0** — isto é, **retry infinito**, com o número
de tentativas parecendo correto.

**5. A routing key original viaja num header.** Na volta do anel, a chave do envelope é o **nome da
fila de retry**, não `video.processed`. Sem o header, o `switch` do `VideoResultHandler` cairia no
`default` e descartaria um resultado perfeitamente válido como malformado.

**6. Corpo ilegível vai para a DLQ, nunca para um `basicAck` silencioso.** Ackar em silêncio
**satisfazia "DLQ vazia" por perda**: o número ficava verde porque a mensagem sumia. Era o caminho do
`video-api` até o PR #10 e o do `notifier` até o PR #13; nos dois, hoje, o corpo ilegível vai **direto**
à DLQ, porque ele não melhora numa segunda leitura e o anel só adiaria a mesma perda por `maxAttempts`
voltas.

⚠️ **Assimetria declarada, e ela é real:** no **worker** o corpo ilegível **não** vai direto à DLQ. O
`readValue` lança `JsonProcessingException`, que é `IOException`, e cai no `basicReject` genérico — logo
a mensagem **passa pelo anel** e só alcança a DLQ depois de `maxAttempts` voltas. A mensagem se
preserva, que é o que importa para o indicador; a forma é que diverge dos outros dois.

**7. Erro permanente não entra no anel.** Repetir um arquivo que não é vídeo três vezes só atrasa a
notificação do RF5 em 3 × o TTL do retry. Erro permanente publica `video.failed` e vai à DLQ na hora.

**8. O que a reentrega precisa reaprender viaja no dado — nunca é recalculado.** O `frameCount` é
gravado na **metadata do objeto** no mesmo `PUT` do zip, e o `zipExpiresAt` é lido do header
`Expiration` que o S3 devolve. Recalcular a data **erraria em até 24 h**, porque a AWS arredonda
`Days: N` para a meia-noite UTC seguinte.

**9. A tentativa é gravada antes da guarda de transição.** `video_processing_attempt` é **trilha de
auditoria, não espelho do estado**: se a gravação acontecesse depois da guarda, toda tentativa recusada
— exatamente as que interessam numa investigação — sumiria do registro.

## O defeito que a idempotência expôs: `Result(zipKey, 0, size, true)`

⚠️ **Aquela assinatura de quatro componentes é a da época do defeito, e já não compila.** O `Result`
nasceu com quatro (`4e4813f`, 2026-12-03) e ganhou `zipExpiresAt` em `36af00b` (2026-12-16); hoje é
`Result(String zipKey, int frameCount, long zipSizeBytes, Instant zipExpiresAt, boolean alreadyProcessed)`.
O título preserva a forma de então porque é dela que o texto trata.

O ramo idempotente — "o zip já existe, não refaça" — devolvia **`frameCount` 0**. Não por descuido: na
reentrega o worker genuinamente **não sabia** quantos quadros havia, porque essa contagem só existia na
extração que já tinha acontecido. O vídeo fechava em `COMPLETED` com **0 quadros**, e a lista mostrava
isso ao usuário.

O defeito era invisível enquanto não havia reentrega. **É o próprio teste do portão que abre a janela
dele** — foi por isso que o conserto entrou junto do portão, e não depois: sem ele, a prova ou
oscilaria ou esconderia o bug.

Conserto: o `PUT` do zip grava `frame-count` na metadata do objeto, e o ramo idempotente a relê. De
quebra, os três `HEAD` que o ramo fazia (`exists` + `sizeOf` + `expirationOf`) viraram **um** `describe`.

⚠️ **Limite declarado:** zip gravado **antes** desta anotação não traz o campo, e aí `0` segue sendo o
único valor afirmável. É o comportamento anterior preservado, não regressão, e tem teste próprio.

## Alternativas consideradas

| Alternativa | Por que não |
|---|---|
| **`basicNack(requeue=true)`** no erro | devolve a mensagem à **cabeça** da fila imediatamente: sem espera, sem contagem e sem DLQ — um laço na velocidade da CPU. E onde o consumidor é o `video-api`, cujo HPA é **por CPU**, o raciocínio — não medido — é que a API escalaria por causa de um laço de erro, com a métrica parecendo carga legítima |
| Plugin **`rabbitmq_delayed_message_exchange`** | não vem na imagem base do RabbitMQ. O anel por TTL (`fila` → DLX → `fila.retry` com TTL → volta) usa só o que o broker já tem |
| **Ackar** a mensagem malformada e seguir | é o caminho que satisfaz o portão **por perda**. A DLQ fica vazia porque nada sobreviveu para entrar nela — o indicador mede o oposto do que afirma |
| Contar tentativa por **`x-death` nas três redes** | funciona em exatamente uma. Nas duas de resultado não há `basicReject`, logo não há entrada `"rejected"`: a volta do TTL grava `"expired"` e o contador ficaria preso em 0 ⇒ retry infinito com aparência de normalidade |
| **Recalcular** `frameCount` e `expiresAt` na reentrega | o worker teria de rebaixar e reabrir o zip, e a data recalculada erra em até 24 h contra o que o storage de fato aplica. O dado correto já existe: basta carregá-lo |
| Chave do zip derivada do **nome do arquivo** | dois vídeos de mesmo nome do mesmo dono colidiriam, e a reentrega poderia criar um segundo objeto. `videoId` é único por construção |
| **Transação distribuída** entre banco e broker | o outbox entrega a mesma garantia com o mecanismo que o PostgreSQL já tem, sem coordenador e sem o modo de falha de um coordenador parado |

## O que o portão do B3 mede — e o que ele **não** mede

Esta seção existe porque a frase *"o teste A passou"* é fácil de esticar, e esticada ela vira afirmação
falsa na banca.

**O que foi medido**, em cluster, em 2026-12-20, na fase 6.5 do runner — das **13:14:39 às 13:16:35**,
dentro de uma sessão que foi das 13:08:45 às 13:19:54: 20 envios, os `complete`
publicados **em rajada**, e o pod do `video-processor` morto com `--force --grace-period=0`
**enquanto havia mensagem em voo** (`messages_unacknowledged >= 1` como pré-condição do kill). Os
**20 chegaram a `COMPLETED` em 62 s** e as **três DLQ fecharam em 0**.

O detalhe que dá valor ao número é `3 em COMPLETED e 1 em voo` no instante do `SIGKILL`: havia uma
mensagem **não confirmada**, então ela voltou à fila e foi **reentregue** ao pod novo — e não houve
drenagem graciosa de rollout.

⚠️ **Mas é preciso ser exato sobre o que essa reentrega exercitou.** O que se vê funcionando é a
reentrega e a **guarda de transição**: cada reentrega publica um `video.processing` com `messageId`
**novo**, então o inbox não o engole — quem recusa a segunda aplicação é a guarda, porque
`PROCESSING → PROCESSING` é falso. O **dedup por `messageId`** e o **ramo idempotente do zip** têm prova
de teste, **não deste portão**: o ramo idempotente só seria exercitado se a morte tivesse ocorrido
**depois** do `PUT` do zip, e o log não distingue os dois casos.

O `--force --grace-period=0` é deliberado: o worker trata `SIGTERM` fechando o canal e o grace é de
120 s, então um `kubectl delete` comum mediria drenagem de rollout em vez de reentrega. ⚠️ *O que um
delete comum faria exatamente com o clipe em andamento **não foi medido** — fechar o canal tende a
derrubar o ack em voo. É raciocínio, não medição.*

**O que este portão NÃO prova, e precisa ser dito assim:**

| Não provado | Por quê |
|---|---|
| **Zero indisponibilidade da API** | quem morre na fase é o `video-processor`. A API não foi derrubada, e `kubectl port-forward` não serve de instrumento para isso: ele fixa num pod só |
| **RF1 — "processar vários vídeos ao mesmo tempo" em escala** | o chart do worker está em `replicaCount: 1` e `prefetch: 1`: a concorrência real é **literalmente 1**. O sistema processa 20 vídeos **em sequência, sem perder nenhum**; processá-los **simultaneamente** é o KEDA, e é bloco B4 |
| **Durabilidade do broker** | o RabbitMQ é **um nó**, com filas clássicas e sem quorum. Perda do nó não foi testada e não está coberta pelo desenho atual |
| **Vídeos grandes** | os clipes da medição são curtos (extração de ~2,2 s cada). O limite superior do ffmpeg está medido em outro lugar, e não é o que este portão exercita |
| **Que a DLQ FUNCIONA** | e esta é a mais importante da lista. **Nenhuma falha foi injetada:** os 20 fecharam em `COMPLETED`, então nenhuma mensagem chegou a uma DLQ. As três em 0 são igualmente compatíveis com *"a DLQ funciona"* e com *"a DLQ está quebrada"*. O caminho positivo é provado por teste (`ResultsRetryRingTest`, `VideoMessageHandlerRingTest`, `NotificationsRetryRingTest`), nunca por este portão |
| **O RF5** | nada falhou, logo nenhum e-mail saiu. O `notifier` apenas ficou de pé |
| **Entrega fora de ordem** | a segunda metade da decisão 3 tem prova de **unidade**, não de cluster: `a_processed_arriving_after_a_failed_does_not_resurrect_the_video` e a gêmea inversa |
| **O ramo idempotente do zip** | ver a ressalva acima: dependeria de a morte ter ocorrido depois do `PUT`, e o log não distingue |

## Consequências

**Positivas**

- Matar o worker no meio de uma extração **não perde vídeo**: medido, com a reentrega atestada pela
  mensagem em voo e não deduzida.
- Toda falha tem destino nomeado — anel, DLQ ou `video.failed` — e **nenhuma tem o destino "sumiu"**.
- A "DLQ vazia" passou a ser um indicador honesto: antes, o caminho malformado a mantinha vazia
  **removendo** a evidência.
- O erro que chega ao usuário é próprio (`RETRIES_EXHAUSTED`) em vez de o erro da última tentativa,
  que diria *"falha de extração"* para o que na verdade foi *"três downloads falharam"*.

**Negativas (aceitas, documentadas)**

- **Nem o inbox nem a trilha de tentativas são purgados.** O inbox cresce uma linha por mensagem
  processada; `video_processing_attempt` cresce **mais rápido**, uma por `video.processing` e por
  `video.failed`, **incluindo as recusadas pela guarda** — que é justamente o ponto dela. Para o volume
  desta entrega é irrelevante; num sistema real é dívida com data marcada.
- **A concorrência é 1.** É decisão de orçamento de memória, não de desenho — e é exatamente o que o
  B4 muda com KEDA.
- **O trabalho é refeito inteiro quando a morte foi antes do `PUT`** — download, ffmpeg e zip —, porque
  o workspace local é descartado a cada passada. Quando o zip **já existe**, nada é refeito nem
  reescrito: o `describe` o encontra e o resultado sai dele. O que não existe é um meio-termo, e é
  deliberado: julgar se um workspace parcial é confiável exigiria checksum de origem.
- **`maxAttempts: 3` é número arbitrado**, não medido contra taxa real de falha transitória.
- **Zip gravado antes do `frame-count` na metadata** reporta 0 quadros na reentrega, como descrito
  acima.

## Em produção, o que poderia mudar

**Quorum queues** em vez de clássicas, com broker replicado, que é o que fecha o item de durabilidade
acima. **Prefetch maior que 1 e réplicas do worker governadas por KEDA** pelo tamanho da fila, que é o
que torna o RF1 observável em vez de afirmado. **Purga do inbox** por janela de retenção, maior que o
tempo máximo de vida de uma mensagem no anel. E **métrica de idade da DLQ** — "quantas mensagens" é
indicador fraco comparado a "há quanto tempo a mais velha está lá".

## Evidências

| Data | Evidência |
|---|---|
| 2026-12-20 | **Portão em cluster**, fase 6.5 das 13:14:39 às 13:16:35: `PORTAO DO B3: 20/20 em COMPLETED em 62s, com o worker morto no meio`, `3 em COMPLETED e 1 em voo` no instante do kill, e `video.submitted.dlq`, `video.results.dlq` e `video.failed.notifications.dlq` **todas em 0**. As nove filas do broker fecharam em 0. Log `.b1-cluster-run-20261220-130845.log` |
| 2026-12-20 | **Teste A no build** — `BrokerConnectionDropGateTest`, CI run 50638026980: `Tests run: 1, Failures: 0, Errors: 0`, **19,50 s contra prazo de 60 s**. Afirma, no mesmo teste: a conexão **foi** derrubada, 20 `video.processed`, **20 `zipKey` distintos**, 20 `video.processing` distintos e DLQ em 0. ⚠️ Nome honesto: *reentrega por queda de conexão* — **matar conexão não é matar processo**, e é por isso que o portão de verdade é o de cluster |
| 2026-12-20 | `the_attempt_is_recorded_even_when_the_transition_is_refused`: vídeo já em `COMPLETED`, chega um `video.processing`, a transição é **recusada** e a linha de tentativa é gravada assim mesmo. Mover a gravação para depois da guarda reprova **só este teste** |
| 2026-12-20 | `announces_the_start_before_running_the_extraction` grava a sequência real e exige `publish:video.processing → process → publish:video.processed`. A ordem é provada por execução, não por inspeção |
| 2026-12-16 | Os anéis de resultado não contaminam a fila do outro serviço, e são **dois** testes com nomes espelhados: `the_ring_never_puts_a_second_copy_in_the_notifier_queue` (`ResultsRetryRingTest`, lado da API) e `the_ring_never_puts_a_second_copy_in_the_api_results_queue` (`NotificationsRetryRingTest`, lado do notifier). As duas filas estão amarradas à MESMA chave `video.failed`, e é isso que torna a volta pelo exchange de trabalho um defeito |
| 2026-12-16 | Não deixar cópia **na própria fila de origem** é outro teste: `a_failed_notice_comes_back_from_the_ring_through_the_default_exchange`, que exige `messageCount(NOTIFICATIONS_QUEUE) == 0` depois da republicação |
| 2026-12-20 | **Entrega fora de ordem**, as duas direções: `a_processed_arriving_after_a_failed_does_not_resurrect_the_video` e `a_failed_arriving_after_a_processed_does_not_undo_the_conclusion`. É a prova da segunda metade da decisão 3, e ela é de **unidade** |
| 2026-12-22 | **Corpo ilegível preservado**, nos dois consumidores de resultado: `a_malformed_result_goes_to_the_dead_letter_queue_with_its_body_intact` (API) e `a_malformed_notice_goes_to_the_dead_letter_queue_with_its_body_intact` (notifier). No notifier, o teste da emenda reprova a volta do `basicAck`: revertido o conserto, falha **exatamente um** teste |
| 2026-12-05 | O S3 real anota a expiração no `PUT` **e** no `HEAD`: `expiry-date="Mon, 14 Dec 2026 00:00:00 GMT", rule-id="expire-videos"` — imediatamente e nomeando a regra. É a fonte do `zipExpiresAt`, e mostra o arredondamento para a meia-noite UTC que torna o recálculo errado |

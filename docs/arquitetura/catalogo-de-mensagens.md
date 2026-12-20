# Catálogo de mensagens

Contrato de mensageria entre `video-api`, `video-processor` e `notifier`. Existe porque **nenhuma
biblioteca é compartilhada em runtime entre os serviços** (G9): cada serviço declara a sua **própria
cópia** de cada DTO, e é este arquivo — não um módulo comum — que mantém as cópias de acordo.

⚠️ **Correção de 2026-12-20, pela regra §11.1 do PLAN.** A primeira versão deste arquivo afirmava que o
G9 era *"travado pelo `maven-enforcer-plugin`"*. **Era falso quando foi escrito:** o plugin não existia
em pom nenhum, e o invariante valia só por disciplina. Agora o portão existe — `maven-enforcer-plugin`
com `bannedDependencies` sobre `br.com.fiap.fiapx:*`, gerenciado no pom raiz e declarado nos **três
módulos de serviço**, nunca no `coverage`, que depende dos três de propósito para o `report-aggregate`.
Provado **reprovando**: com uma dependência de `notifier` injetada no `video-api`, o `validate` morre em
`BUILD FAILURE` com a mensagem do G9.

Toda afirmação aqui foi lida no código em **2026-12-16**; os arquivos de origem estão citados.

## Topologia

Um exchange `direct` para o trabalho e dois para o anel de retry, todos **duráveis**:

| exchange | tipo | papel |
|---|---|---|
| `fiapx.videos` | direct | onde todo evento de negócio é publicado |
| `fiapx.videos.retry` | direct | destino do dead-letter da `video.submitted` |
| `fiapx.videos.dlx` | direct | destino final do que esgotou as tentativas |
| `""` (default) | — | entrega direta numa fila **pelo nome**, usada só na volta dos anéis de resultado |

| fila | quem declara | ligada a | argumentos |
|---|---|---|---|
| `video.submitted` | API **e** worker | `fiapx.videos` / `video.submitted` | `x-dead-letter-exchange: fiapx.videos.retry` |
| `video.submitted.retry` | API **e** worker | `fiapx.videos.retry` / `video.submitted` | DLX de volta ao `fiapx.videos` + `x-message-ttl` |
| `video.submitted.dlq` | API **e** worker | `fiapx.videos.dlx` / `video.submitted` | nenhum |
| `video.results` | API | `fiapx.videos` / `video.processed` **e** `/ video.failed` | **nenhum** |
| `video.results.retry` | API | nenhuma (recebe por publicação explícita) | DLX `""` → `video.results` + `x-message-ttl` |
| `video.results.dlq` | API | nenhuma (recebe por publicação explícita) | nenhum |
| `video.failed.notifications` | notifier | `fiapx.videos` / `video.failed` | **nenhum** |
| `video.failed.notifications.retry` | notifier | nenhuma | DLX `""` → `video.failed.notifications` + `x-message-ttl` |
| `video.failed.notifications.dlq` | notifier | nenhuma | nenhum |

Três consequências que não são óbvias:

- **A API declara a família do `video.submitted` também.** Sem isso, uma submissão feita antes do
  primeiro boot do worker sai do exchange e não chega a fila nenhuma, **sem erro**. O preço é que
  `fiapx.rabbitmq.retry-delay` precisa ser o **mesmo valor** nos dois serviços: `x-message-ttl`
  divergente faz o `queueDeclare` falhar com **406 `PRECONDITION_FAILED`** e fecha o canal.
- **`video.results` e `video.failed.notifications` ficam com argumentos nulos de propósito.** O PVC do
  broker é persistido, então elas sobrevivem a restart e a `helm upgrade`; redeclará-las com
  `x-dead-letter-exchange` daria 406. Por isso cada anel de resultado é feito de **filas novas** mais
  **republicação explícita**.
- **A volta desses dois anéis não passa pelo `fiapx.videos`.** As duas filas estão ligadas à **mesma**
  chave `video.failed`: republicar no exchange compartilhado mandaria um segundo e-mail do RF5 a cada
  volta do lado da API, e faria a API reaplicar a falha a cada volta do lado do notifier. O exchange
  default entrega direto na fila cujo nome é a routing key.

## Routing keys

| routing key | publica | consome |
|---|---|---|
| `video.submitted` | `video-api` (pelo outbox) | `video-processor` |
| `video.processed` | `video-processor` | `video-api` |
| `video.failed` | `video-processor` | `video-api` **e** `notifier` |

**`video.processing` ainda não existe.** Ela entra na etapa D do B3, junto do `case` que a aplica.
Chave sem `case` correspondente vira `MalformedResultException` no `VideoResultHandler`, e o
`VideoResultConsumer` **republica a mensagem na `video.results.dlq`** antes de ackar: ela não volta ao
anel — corpo ilegível não melhora numa segunda leitura — e **não se perde**.

## Payloads

Todos são JSON UTF-8, `content-type: application/json`, `delivery-mode: 2` (persistente). Campo
ausente e campo `null` são equivalentes: nenhum consumidor distingue os dois.

### `video.submitted`

Nasce na **mesma transação** da transição para `RECEIVED`, numa linha do `outbox_message`; quem
publica é o `OutboxRelay`. Publicar direto do interactor seria dual-write.

| campo | tipo | nulo? | nota |
|---|---|---|---|
| `messageId` | string | não | UUID; chave de deduplicação do inbox |
| `videoId` | string | não | UUID |
| `ownerId` | string | não | o `sub` do JWT |
| `sourceKey` | string | não | chave do objeto de entrada |
| `recipientEmail` | string | **sim** | claim `email` do JWT |
| `submittedAt` | string | não | ISO-8601 |

Origem: `CompleteUploadInteractor`, `VideoSubmittedMessage` (worker).

### `video.processed`

| campo | tipo | nulo? | nota |
|---|---|---|---|
| `messageId` | string | não | UUID |
| `videoId` | string | não | UUID |
| `ownerId` | string | não | |
| `zipKey` | string | não | consumidor **rejeita** o evento sem ela |
| `frameCount` | number | não | na reentrega idempotente vem da metadata `frame-count` do próprio zip; **0** só para zip gravado antes dessa anotação |
| `zipSizeBytes` | number | não | |
| `zipExpiresAt` | string | **sim** | ISO-8601, **aprendido do header, nunca recalculado** |
| `processedAt` | string | não | ISO-8601 |

Origem: `VideoMessageHandler`, `VideoProcessedMessage` (API e worker).

### `video.failed`

| campo | tipo | nulo? | nota |
|---|---|---|---|
| `messageId` | string | não | UUID |
| `videoId` | string | **sim** | nulo quando o corpo original era ilegível |
| `ownerId` | string | **sim** | idem; o `notifier` **rejeita** a notificação sem ele |
| `recipientEmail` | string | **sim** | copiado do `video.submitted` |
| `errorCode` | string | não | `ProcessingErrorCode` |
| `errorMessage` | string | sim | detalhe técnico |
| `attempts` | number | não | |
| `failedAt` | string | sim | ISO-8601 |

Origem: `VideoMessageHandler`, `VideoFailedMessage` (API, worker e notifier).

## Headers de controle

| header | quem escreve | para quê |
|---|---|---|
| `x-fiapx-attempts` | API e notifier | contador de voltas do anel de resultado |
| `x-fiapx-routing-key` | API | preserva a chave original, porque na volta o envelope traz o nome da fila |
| `x-death` | o broker | contagem de rejeições da `video.submitted`, lida por `DeliveryAttempts` |

**O `x-death` não serve para os anéis de resultado.** Ele só registra `reason: "rejected"`, que vem de
`basicReject`; republicação explícita produz `reason: "expired"` na volta do TTL. Por isso o contador é
header próprio.

⚠️ O broker devolve header de texto como `LongStringHelper.ByteArrayLongString`, **não** como `String`:
ler com cast estoura em runtime. Use `toString()`.

## Regras de compatibilidade

1. **Todo consumidor tolera campo que não conhece.** Os quatro DTOs de entrada levam
   `@JsonIgnoreProperties(ignoreUnknown = true)`: `VideoProcessedMessage` e `VideoFailedMessage` da API,
   `VideoFailedMessage` do notifier e `VideoSubmittedMessage` do worker. Isso é **contrato, não
   preferência** — sem a anotação, o campo `recipientEmail` que o worker acrescentou ao `video.failed`
   para o notifier faria **toda falha virar malformada na API**, que consome a mesma chave.
2. **Produtor nunca remove nem renomeia campo.** Acrescentar é compatível; tirar não é.
3. **Campo novo nasce opcional.** A fila é persistida: mensagem publicada antes da mudança continua
   chegando sem ele, e o consumidor precisa funcionar nesse caso. É por isso que o `notifier` cai no
   endereço derivado de `ownerId` quando o `recipientEmail` não vem.
4. **Chave nova e o `case` que a aplica entram no mesmo commit.** Caso contrário a mensagem termina na
   `video.results.dlq` — preservada para inspeção, mas o vídeo não fecha.
5. **Mudar `x-message-ttl` exige mudar nos dois serviços que declaram a fila.** Senão, 406.

## O que o ambiente local não prova

O **S3Mock** aceita e relê `put-bucket-lifecycle-configuration` e **não aplica** (medido 2026-12-04):
o objeto não ganha anotação de expiração. Logo `zipExpiresAt` chega **sempre nulo** no ambiente local, e
isso é o comportamento correto, não um defeito. Contra o **S3 real** (medido 2026-12-05 no lab, regra
`Days: 7`), tanto o `PUT` quanto o `HEAD` respondem
`Expiration: expiry-date="Mon, 14 Dec 2026 00:00:00 GMT", rule-id="expire-videos"` — imediatamente.
**`Days: 7` não é 168 h:** a AWS arredonda para a meia-noite UTC seguinte, então `criado + 7 dias`
calculado por nós erra em até 24 h. Quem manda é o header.

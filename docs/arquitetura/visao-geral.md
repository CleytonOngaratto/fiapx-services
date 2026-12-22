# Arquitetura — visão geral

O FIAP X recebe vídeos, extrai um quadro por segundo de cada um e devolve um `.zip` com os quadros.
São **três microsserviços** Quarkus, um front separado, e **nenhuma chamada síncrona entre serviços**:
tudo o que um serviço precisa contar a outro viaja como mensagem.

> Este é o desenho **proposto e implementado**. As duas arestas ainda não implementadas estão
> tracejadas e nomeadas abaixo do diagrama.

## O desenho

```mermaid
flowchart TB
    SPA["web (SPA)<br/>React + nginx"]
    API["video-api<br/>identity + video"]
    PG[("PostgreSQL")]
    MQ{{"RabbitMQ<br/>direct + DLX + anéis de retry"}}
    W["video-processor<br/>ffprobe · ffmpeg · zip"]
    NOTIF["notifier"]
    OBJ[("S3Mock / S3")]
    RD[("Redis<br/>progresso, TTL 1 h")]
    MAIL["Mailpit / SMTP"]

    SPA -->|"1. POST /videos (JSON)"| API
    API -->|"2. URL assinada de PUT"| SPA
    SPA ==>|"3. bytes direto ao storage"| OBJ
    SPA -->|"4. POST /videos/.../complete"| API
    API --- PG
    API -->|"outbox relay"| MQ
    MQ -->|"video.submitted"| W
    W -->|"video.processing · video.processed · video.failed"| MQ
    MQ -->|"resultados"| API
    MQ -->|"video.failed"| NOTIF
    NOTIF --> MAIL
    W --- OBJ
    W -.->|"frames_done / frames_total"| RD
    API -.->|"leitura best-effort"| RD
```

**As duas arestas tracejadas são as únicas não implementadas**, e são as duas pontas do mesmo item. O
progresso por Redis está decidido e com o manifesto escrito em `fiapx-infra/k8s/redis.yaml` (**64 Mi de
limite** ali; o compose de desenvolvimento usa outro número), mas ainda não há produtor nem consumidor: `framesDone` e `framesTotal` chegam **nulos** no `VideoResponse`, de propósito e com teste
que o declara. O campo é **best-effort e decorativo** — quem é autoritativo é o `status`, que vem do
PostgreSQL. Se a chave expirar, a barra fica vazia e o status continua certo.

## O caminho de um vídeo, e por que ele tem quatro passos

A decisão mais importante do desenho é que **os bytes do vídeo nunca passam pela API**. O navegador
pede uma URL assinada, envia o arquivo **direto ao object storage** e só então avisa a API de que
terminou. É o padrão *claim check*: a mensagem carrega a **chave** do objeto, nunca o objeto.

1. `POST /videos` — a API cria o registro em `AWAITING_UPLOAD` e devolve uma URL de `PUT` assinada.
2. O navegador faz o `PUT` **no storage**, não na API.
3. `POST /videos/{id}/complete` — a API marca `RECEIVED` e grava a mensagem no **outbox**, na mesma
   transação do banco.
4. O *relay* lê o outbox e publica `video.submitted`. O vídeo passa a `QUEUED`.

Isso é o que permite a um pod de 512 Mi aceitar um arquivo de centenas de MB: ele nunca o segura na
memória. E é o que torna a superfície de CORS do **bucket** parte do desenho, não acidente — o `PUT`
atravessa origens por construção.

## Máquina de estados

```mermaid
stateDiagram-v2
    [*] --> AWAITING_UPLOAD
    AWAITING_UPLOAD --> RECEIVED: POST /complete
    RECEIVED --> QUEUED: relay publicou video.submitted
    QUEUED --> PROCESSING: video.processing
    PROCESSING --> COMPLETED: video.processed
    QUEUED --> COMPLETED: video.processed sem ter passado por PROCESSING
    PROCESSING --> FAILED: video.failed
    QUEUED --> FAILED: video.failed
    COMPLETED --> [*]
    FAILED --> [*]
```

`QUEUED` **distinto** de `RECEIVED` é a prova visível de que o outbox funciona: só há `QUEUED` depois
de a mensagem existir no broker.

**`QUEUED → COMPLETED` não é atalho nem descuido — é o que torna o `video.processing` descartável.** Esse
evento é publicado antes da extração e **não** espera confirm próprio; perdê-lo numa falha recuperável é
inofensivo justamente porque o vídeo ainda fecha vindo de `QUEUED`. Sem essa aresta, um evento de
progresso perdido prenderia o vídeo.

`COMPLETED` carrega `zipKey`, `frameCount`, `zipSizeBytes` e `zipExpiresAt`; `FAILED` carrega
`errorCode`, `errorMessage` e `attempts`.

**Estado terminal nunca transiciona.** Dedup por `messageId` resolve *mensagem repetida*, mas não
resolve *mensagem fora de ordem* — com anel de retry e DLQ, um `video.processed` pode chegar **depois**
de um `video.failed`. São necessárias as duas defesas, e a segunda mora no domínio, como guarda de
transição. O raciocínio completo está no [ADR-003](adr/ADR-003-reentrega-e-idempotencia.md).

## Onde cada decisão está escrita

| Assunto | Documento |
|---|---|
| Contrato de mensageria: exchanges, filas, routing keys, payloads, compatibilidade | [`catalogo-de-mensagens.md`](catalogo-de-mensagens.md) |
| Por que `identity` é módulo do `video-api`, e não um quarto serviço | [ADR-001](adr/ADR-001-identity-como-modulo.md) |
| JWT RS256, onde a chave mora, TTL, e por que o `videoId` é UUIDv4 | [ADR-002](adr/ADR-002-jwt-rs256-e-chaves.md) |
| Reentrega, idempotência, e o que a "DLQ vazia" prova | [ADR-003](adr/ADR-003-reentrega-e-idempotencia.md) |
| O que o ambiente local **não** pega, e o que muda em produção | `fiapx-infra/docs/arquitetura/local-vs-producao.md` |
| Contrato HTTP | `video-api/docs/api/openapi.yaml`, **gerado pelo build** |

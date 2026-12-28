# fiapx-services

Os microsserviços do **FIAP X — Sistema de Processamento de Vídeos**. Maven multi-module, **Java 25 +
Quarkus 3.40 LTS**. São **quatro** módulos no reator: os três de serviço, cada um com Dockerfile e
chart próprios, e `coverage`, que **não tem nenhum dos dois** — ele só agrega os relatórios do JaCoCo.

| Módulo | Responsabilidade | Estado |
|---|---|---|
| `video-api` | única superfície HTTP pública: identidade, upload assinado, status e download | funcional; **o único com banco** |
| `video-processor` | ffprobe → ffmpeg → zip → upload; é o serviço que escala | funcional; escala por réplica, **autoescala ainda não** |
| `notifier` | e-mail de falha | funcional; **não deduplica mensagem** |

As dependências de runtime (PostgreSQL, RabbitMQ, Redis, object storage, Mailpit) vivem em
[`fiapx-infra`](https://github.com/CleytonOngaratto/fiapx-infra); o front, em
[`fiapx-web`](https://github.com/CleytonOngaratto/fiapx-web).

## Arquitetura

O desenho, o caminho de um vídeo e a máquina de estados estão em
[`docs/arquitetura/visao-geral.md`](docs/arquitetura/visao-geral.md). As decisões que não se leem no
código — e o que cada uma custou — ficam nos ADRs:

| ADR | Decisão |
|---|---|
| [ADR-001](docs/arquitetura/adr/ADR-001-identity-como-modulo.md) | `identity` é módulo do `video-api`, não um quarto serviço |
| [ADR-002](docs/arquitetura/adr/ADR-002-jwt-rs256-e-chaves.md) | JWT RS256, chaves em volume, TTL de uma hora, `videoId` UUIDv4 |
| [ADR-003](docs/arquitetura/adr/ADR-003-reentrega-e-idempotencia.md) | Reentrega, idempotência, e o que a "DLQ vazia" prova |
| [ADR-004](docs/arquitetura/adr/ADR-004-por-que-nao-eks.md) | Por que o cluster oficial é local, e por que o EKS não é aplicado |

## Rodar

```bash
# 1. as dependências, no repositório de infra
cd ../fiapx-infra/dev && docker compose up -d

# 2. o build (exige JDK 25)
cd ../../fiapx-services && ./mvnw clean verify

# 3. a API
java -jar video-api/target/quarkus-app/quarkus-run.jar
```

⚠️ A porta **8080** pode estar ocupada pelo container do projeto base (`projeto-fiapx:local`). Use
`-Dquarkus.http.port=8081` ou pare aquele container.

## Convenção interna dos módulos

Fatias verticais por contexto, cada uma internamente Clean — herdada das Fases 2, 3 e 4:

```
<contexto>/
├── domain/entity          Java puro, zero framework
├── usecase/
│   ├── interactor         classes puras, SEM anotação de injeção
│   └── port/{in,out}      as fronteiras
├── adapter/
│   ├── controller         recursos JAX-RS
│   ├── dto · presenter    entrada e saída
│   └── gateway            implementações de port/out
└── infrastructure/config  o único lugar onde se faz `new`, via @Produces
```

**ArchUnit garante a regra**, não a boa vontade: domínio livre de framework, `usecase` sem
`infrastructure` e sem `adapter`, domínio e usecase sem SDK de fornecedor, e interactors sem anotação
de injeção. São testes, e quebram o build.

## O upload é assinado, e são dois endpoints

`POST /videos` devolve uma **URL assinada**; o navegador faz `PUT` dela **direto no object storage**, e
os bytes nunca passam pela JVM. Isso mantém o pod da API pequeno e torna o *Claim Check* literal.

A consequência não óbvia é que o adapter precisa de **dois endpoints distintos** para o mesmo storage:

| Propriedade | Quem usa | No cluster vale |
|---|---|---|
| `quarkus.s3.endpoint-override` | o `S3Client`, do lado servidor (`HEAD`, `GET`) | o nome interno do serviço |
| `fiapx.s3.public-endpoint` | **só o `S3Presigner`** | um endereço que o **navegador** resolve |

Confundir os dois gera uma URL que o servidor alcança e o navegador não — falha que só aparece no
console do navegador. Quanto a CORS, o número de superfícies **depende do ambiente**: no dev local são
duas — a da API (`quarkus.http.cors.*`), porque a SPA roda em outra porta, e a do bucket. **No cluster é
uma só**: o nginx da SPA repassa `/api` para o Service da API, então a API é mesma origem, e sobra a do
bucket — que não pode desaparecer, porque o PUT assinado vai do navegador direto ao storage.

## Testes

`./mvnw clean verify` roda tudo e aplica o gate de cobertura (**LINE ≥ 80% por módulo**). O módulo
`coverage` não tem código: ele só soma os relatórios dos três num único, em
`coverage/target/site/jacoco-aggregate/`.

O adapter de storage é exercido contra um **servidor que fala a API do S3**, não contra um dublê de
código: `S3ObjectStorageGatewayTest` sobe um `S3MockContainer` (Adobe S3Mock) com Testcontainers e
prova que a URL assinada **aceita o PUT** e que o objeto passa a existir. Mockar o adapter provaria
apenas que uma string foi gerada.

⚠️ **Até 2026-12-27 esta seção dizia *"sobe um S3 real"*, e isso era falso desde a primeira versão:**
a frase e a chamada `new S3MockContainer(...)` entraram no **mesmo commit** (`217366e`, 2026-11-26). O
que o mock **não** pega está medido em
[`fiapx-infra/docs/arquitetura/local-vs-producao.md`](https://github.com/CleytonOngaratto/fiapx-infra/blob/main/docs/arquitetura/local-vs-producao.md):
ele não valida assinatura, aceita a regra de ciclo de vida sem aplicá-la, e aprova **qualquer** origem
no preflight de CORS. Só o S3 real reprova os três.

## API

`video-api/docs/api/openapi.yaml` é **gerado pelo build**, não escrito à mão.

O contrato de **mensageria** — exchanges, filas, routing keys, payload de cada evento e as regras de
compatibilidade entre as cópias dos DTOs — vive em
[`docs/arquitetura/catalogo-de-mensagens.md`](docs/arquitetura/catalogo-de-mensagens.md). Ele existe
porque nenhuma biblioteca é compartilhada em runtime entre os serviços: cada um declara a própria
cópia de cada DTO.

# ADR-001 — `identity` como módulo do `video-api`, não como quarto serviço

> Escrito em 2026-12-07, com as medições do bloco B2 desta fase.

- **Status:** Aceita (2026-12-07)
- **Decisores:** dono do projeto, com análise e medições do assistente de IA
- **Relacionados:** [ADR-002 — JWT RS256 e as chaves](ADR-002-jwt-rs256-e-chaves.md) ·
  `PLAN-FASE5.md` §5.7 (fatias verticais), §8.2 (BOLA), G4 e G10 — documento de planejamento, **não versionado**

## Contexto

O RF3 do edital pede autenticação de usuários. A Fase 4 resolvia isso num componente **separado**
(`auth-serverless`, uma Lambda), então a pergunta óbvia — e que a banca pode fazer — é por que esta fase
regride para um módulo dentro de um serviço que já existe.

Três fatos delimitam a escolha, e nenhum deles é preferência:

1. **O RT1 trava a contagem em três microsserviços** (`video-api`, `video-processor`, `notifier`). Um quarto
   serviço mudaria o desenho entregue, não só o código.
2. **O orçamento de memória do cluster local não tem folga para outra JVM.** O minikube roda com 4608 Mi e, com
   os quatro deployments de pé, o nó reportava 3122 Mi de 4608 Mi alocados. Cada serviço Quarkus pede
   `requests.memory: 512Mi`, **menos o `notifier`, que pede 256Mi** desde `4e7c9f8` (2026-12-03) — quatro dias
   antes desta ADR, que mesmo assim escrevia "cada serviço". Pior: o host desta máquina **pagina em repouso**
   (commit de 25,42 GB sobre 7,79 GB físicos), e o modo de falha medido não é "o pod não sobe" — é o pod ficar
   `Ready` e não responder.
3. **A superfície que o B2 tinha de fechar não é "onde mora o login", é "de onde vem o `ownerId`".** Até o B1
   toda rota da API lia um header `X-Owner-Id`, que qualquer cliente escrevia com qualquer valor: era a
   vulnerabilidade BOLA que a banca da Fase 4 citou nominalmente. Fechá-la exige que a identidade venha do `sub`
   de um token assinado — e isso é independente de o emissor ser um processo próprio ou não.

## Decisão

**`identity` é uma fatia vertical dentro do `video-api`**, no pacote `br.com.fiap.fiapx.identity`, com a mesma
estrutura das outras (`domain` → `usecase` → `adapter` → `infrastructure`) e **sem nenhuma dependência de
compilação para a fatia `video`, nas duas direções**. Ela expõe `POST /auth/register` e `POST /auth/login`,
guarda `app_user` no **mesmo schema** do `video`, e emite o JWT que todas as rotas de `/videos` passam a exigir.

A fronteira é imposta por **regra de arquitetura, não por disciplina**: o `ArchitectureTest` reprova o build se
qualquer classe de `..identity..` depender de `..video..` ou o contrário.

## Alternativas consideradas

| Alternativa | Por que não |
|---|---|
| **Quarto microsserviço** (`identity-api`, banco próprio) | muda a contagem travada pelo RT1 e acrescenta uma JVM de 512 Mi a um cluster com 1486 Mi livres no nó e um host que já pagina. Entregaria isolamento de schema por um custo que a demo pagaria em instabilidade |
| **Lambda, como o `auth-serverless` da Fase 4** | o Kubernetes local é o ambiente oficial desta fase e o EKS é bônus descartável. Uma Lambda tornaria a autenticação indisponível no ambiente que a banca vai executar |
| **Keycloak ou outro IdP no cluster** | resolve o RF3 sem escrevermos código de identidade, mas custa de 512 Mi a 1 GB de heap e um banco próprio — o mesmo problema de orçamento, agravado; e o RF3 pede que o sistema tenha login, não que integre um produto |
| **Manter `X-Owner-Id` e só documentar o risco** | é a vulnerabilidade que a banca já apontou uma vez |

## Consequências

**Positivas**

- A identidade passa a vir do `sub` de um JWT RS256 verificado; **trocar de identidade exige a chave privada**,
  não um header. Os dois cenários BDD do B2 provam o 403 nos dois verbos que o DoD exige.
- Zero *ripple*: o `sub` **é** o username, então as chaves `videos/{owner}/` e `zips/{owner}/` do S3 não mudam,
  os objetos já gravados seguem válidos, e o `emailOf(ownerId)` do `notifier` continua coerente.
- Nenhum salto de rede, nenhum segundo *round-trip* no caminho de login, nenhum serviço novo para empacotar,
  versionar e observar.

**Negativas (aceitas, documentadas)**

- **`identity` e `video` compartilham schema.** O invariante "nenhum serviço acessa o banco de outro" continua
  valendo **entre os três serviços**, mas não separa estas duas fatias: um `select` mal escrito em `identity`
  alcança a tabela `video`. O que impede isso é a regra do ArchUnit mais a convenção de uma fatia nunca tocar a
  persistência da outra — barreira de build, não de banco.
- ~~**Dívida nomeada: o `notifier` não lê o e-mail que o `identity` guarda.**~~ **FECHADA no B3, etapa C**
  (decisão 2 do dono em 2026-12-11), e não no B4 como esta linha previa. O destinatário agora **viaja no
  evento**: o `identity` assina o claim `email` no JWT, o `video-api` o copia do token para o payload do
  `video.submitted`, o `video-processor` o repassa ao `video.failed` e o `notifier` o usa. O banco de outro
  serviço continua intocado, que era o ponto.
  **O `TemplateRecipientDirectoryGateway` fica, como fallback e não como caminho normal:** a fila do broker
  é persistida, então uma mensagem publicada antes do claim existir ainda chega sem o campo, e perder a
  notificação do RF5 por isso seria pior do que degradar o endereço. O texto original da dívida, para
  registro: o gateway devolvia `ownerId.toLowerCase() + "@" + domain` **sem consulta alguma**, enquanto
  `app_user` guardava desde o B2 um e-mail real informado no cadastro que ninguém usava.
- O `video-api` acumula duas razões para mudar. Com duas fatias e uma regra que as separa, é um custo pequeno;
  com cinco, não seria.

## Em produção, o que poderia mudar

Autenticação por um **IdP gerenciado** (Cognito, Keycloak, Auth0), com o `video-api` apenas verificando o token
por JWKS em vez de emiti-lo — o que apagaria a fatia `identity` inteira e, com ela, a chave privada do cluster.
Se ainda assim fizesse sentido um serviço próprio, ele teria **banco próprio**, e a fronteira passaria a ser de
rede e de credencial, não de regra de build.

## Evidências

| Data | Evidência |
|---|---|
| 2026-12-07 | `ArchitectureTest` com **10 regras**, todas verdes, entre elas `identity_and_video_do_not_know_each_other`, que verifica as duas direções; `grep` confirma zero referência cruzada no código de produção |
| 2026-12-07 | Dois cenários BDD em português (`acesso-negado.feature`): o usuário B recebe **403** tanto em `GET /videos/{id}/download` quanto em `POST /videos/{id}/complete` de um vídeo do usuário A, com o dono vindo do `sub` |
| 2026-12-07 | `POST /videos` sem token → **401**; com token expirado → **401**; com token assinado pela chave certa e `iss` diferente → **401** |
| 2026-12-07 | `GET /q/health/live` e `/q/health/ready` respondem **200 sem token**, com `@Authenticated` na classe do `VideoResource` — medido em `@QuarkusTest` antes de qualquer rodada de cluster, porque o modo de falha seria CrashLoop pela `startupProbe` |
| 2026-12-07 | Cobertura de linhas do `video-api` em **0,8116** (530/653) com a fatia nova dentro do denominador: `identity` acrescentou 125 linhas e cobriu 103 delas |
| 2026-12-06 | Nó do minikube com os 4 deployments de pé: 3122 Mi de 4608 Mi alocados — a medição que descarta uma quinta JVM |

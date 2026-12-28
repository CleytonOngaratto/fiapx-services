# ADR-002 — JWT RS256, chaves em volume e TTL de uma hora

> Escrito em 2026-12-07, com as medições do bloco B2 desta fase.

- **Status:** Aceita (2026-12-07)
- **Decisores:** dono do projeto, com análise e medições do assistente de IA
- **Relacionados:** [ADR-001 — `identity` como módulo](ADR-001-identity-como-modulo.md) ·
  `PLAN-FASE5.md` §8.2 (BOLA), §8.4 (segredos) ·
  `fiapx-infra/docs/arquitetura/local-vs-producao.md` §2. O `PLAN-FASE5.md` é documento de planejamento, **não versionado**

## Contexto

Com o `X-Owner-Id` eliminado, o `ownerId` de cada operação passa a sair do `sub` de um token. Isso transfere a
segurança do fluxo inteiro para três perguntas: **que algoritmo assina**, **onde a chave mora** e **quanto tempo
o token vale**. Cada uma tem um modo de falha silencioso — configuração que parece certa, build verde, e o erro
só aparece no cluster ou na demo.

## Decisão

**RS256**, com par RSA 2048. A chave privada assina no `identity`; a pública verifica em toda rota de `/videos`.

**As chaves vêm de um `Secret` pré-existente, montado como volume**, e **o chart não as templata**. O
`secret.yaml` do chart nasce de `values.yaml`, isto é, de dentro do Git — exatamente o que o §8.4 proíbe. Quem
cria o recurso é `fiapx-infra/scripts/create-jwt-keys-secret.sh`, a partir de `.secrets/` na raiz, fora de todo
repositório; o par é **durável** e é **gerado se faltar**, para que um clone novo funcione sem passo manual. O
volume monta em `/deployments/secrets` com `defaultMode: 0440` e o `fsGroup: 1001` que o deployment já tinha, e
**só no `video-api`**.

**TTL de 3600 s, explícito.** As duas réplicas mínimas do HPA **compartilham o par**. **Rotação é não-objetivo
declarado** desta fase.

## Alternativas consideradas

| Alternativa | Por que não |
|---|---|
| **HS256** com segredo compartilhado | quem verifica também pode assinar. Hoje o emissor e o verificador são o mesmo processo, então não há ganho imediato — mas o caminho de produção é mover a emissão para um IdP e deixar o `video-api` só verificando por JWKS, e com HS256 esse passo exigiria trocar o algoritmo e a configuração. RS256 custa o mesmo agora e não cobra depois |
| **Chaves em variável de ambiente** (ConfigMap ou `Secret` via `envFrom`) | PEM multilinha em env é frágil, aparece em `kubectl describe` do pod e em todo dump de ambiente, e não ganha nada: o volume já existe como mecanismo e entrega `0440` |
| **`Secret` templatado pelo chart** | põe a chave privada no `values.yaml`, logo no Git. É o que o §8.4 proíbe nominalmente |
| **TTL curto (5 min, o default) com *refresh token*** | o fluxo de refresh é escopo novo que o RF3 não pede, e o default de 5 min atravessa no meio de uma tomada da demo — o sintoma é um 401 no meio da narração, que lê como "o app quebrou" |
| **Rotação de chave** com duas públicas aceitas | desejável, e fora do escopo: exigiria JWKS ou `mp.jwt.verify.publickey.location` apontando para um conjunto, mais um procedimento de troca. Declarado como não-objetivo em vez de meio-implementado |

## Consequências

**Positivas**

- Trocar de identidade exige a chave privada. O 403 de BOLA deixa de depender de o cliente ser honesto.
- A chave privada não existe em Git, em `values.yaml`, em ConfigMap nem em variável de ambiente; o script é
  reexecutável e o par sobrevive a `helm uninstall`.
- O caminho de produção (IdP externo, só verificação aqui) não exige trocar algoritmo.

**Negativas (aceitas, documentadas)**

- **Uma chave, nenhuma rotação.** Chave comprometida significa gerar outra e reiniciar o deployment; não há
  período de aceitação dupla.
- **O `video-api` emite e verifica com o mesmo par**, então quem conseguir ler o volume de um pod pode forjar
  token de qualquer usuário. Mitigado por `readOnly: true`, `0440`, `runAsNonRoot` e o `Secret` não estar no Git.
- **bcrypt custa CPU** num pod de `requests.cpu: 200m` com HPA em 60%. Para um login por sessão é irrelevante;
  se o HPA oscilar durante a demo, é o primeiro suspeito.
- **O `expiresInSeconds` da resposta é lido da mesma propriedade que o SmallRye usa para calcular o `exp`**
  (`smallrye.jwt.new-token.lifespan`), de propósito: dois valores independentes divergiriam em silêncio.

## Quatro armadilhas de configuração, medidas

| Armadilha | O que acontece se errar |
|---|---|
| **`mp.jwt.verify.issuer` e `smallrye.jwt.new-token.issuer` são os dois lados ou nenhum** | o `iss` só é posto se a propriedade de emissão existir. Configurar só o verificador entrega token sem `iss` e **401 em tudo**, com o módulo parecendo pronto |
| **`smallrye.jwt.new-token.lifespan` tem default de 300 s** | lido no bytecode de `smallrye-jwt-build:4.6.4`: `getConfigProperty("smallrye.jwt.new-token.lifespan", Long.class, 300L)`. Sem valor explícito, o token morre no meio da demo |
| **`quarkus.smallrye-openapi.security-scheme` é BUILD_TIME** | fase `BUILD_TIME` no config model da plataforma 3.40.1.2. Posta por env no ConfigMap, é **ignorada em silêncio** e o OpenAPI sai sem `components.securitySchemes`. Por isso ela mora só no `application.properties`, e o `configmap.yaml` carrega apenas as de runtime (`MP_JWT_*`, `SMALLRYE_JWT_*`) |
| **`*.pem` solto no `.gitignore` engole o par de teste** | o par de `src/test/resources/` **tem** de ser versionado: é com ele que os testes assinam offline. Com `*.pem` seco, a CI quebra em "key not found", que parece erro de configuração do Quarkus e é `.gitignore`. O padrão correto é `**/src/main/resources/*.pem` — e o `**/` não é decorativo: num repositório multi-módulo, `src/main/resources/*.pem` ancora no diretório do `.gitignore` e não casa com nada |

## O `videoId` fica UUIDv4, e o §8.2 do PLAN foi emendado

O §8.2 dizia *"`videoId` **UUIDv7** — nunca sequence"*, e o código do B1 usa `UUID.randomUUID()`, que
é **v4**. A divergência era real e silenciosa. Fechada em **2026-12-08**, com o dono delegando a
análise; o raciocínio abaixo é do agente e está aqui para poder ser revertido com uma frase.

**O v4 satisfaz a intenção do bullet melhor que o v7.** O título do item é *"chaves não adivinháveis e
escopadas"* e a proibição explícita é *"nunca sequence"*:

| | bits aleatórios | vaza o instante de criação |
|---|---|---|
| **UUIDv4** | **122** | não |
| UUIDv7 | 74 (48 bits de timestamp Unix em ms, em claro) | **sim, ao milissegundo** |

O v7 é *de propósito* parcialmente sequencial — é a razão de ele existir. Num sistema cujo argumento
de segurança principal é o BOLA, e onde o `videoId` viaja em URL que o cliente guarda
(`/videos/{id}/download`) e em chave de S3, o v7 **entregaria** a hora de criação a quem tem o link.
Pequeno, mas é informação a mais, não a menos.

**O que o v7 traria é localidade de índice, e aqui ela não paga.** Inserção com prefixo crescente cai
na borda direita do B-tree em vez de espalhar por páginas — importa em volume alto de escrita, por
divisão de página e amplificação de WAL. Medido neste sistema: a drenagem faz **10 clipes em 22 s**, e
o §12.1 orça a janela da demo em 60–120 s, isto é **~27 a ~55 clipes**. A tabela `video` do entregável
inteiro terá dezenas de linhas, talvez poucas centenas. Um B-tree desse tamanho cabe em punhado de
páginas: a localidade é irrelevante por ordens de magnitude.

**E o custo de trocar não é zero.** Medido no `javap` de `java.util.UUID` do **JDK 25.0.5.1**: existem
`randomUUID()` (v4), `nameUUIDFromBytes` (v3) e `fromString` — **não há gerador de v7**. Logo a troca
seria dependência nova (nenhum BOM da plataforma gerencia uma) ou ~15 linhas de manipulação de bits
escrita à mão — exatamente a classe de código que *parece* certo e erra em detalhe (monotonicidade
dentro do mesmo milissegundo, bits de versão e variante), pedindo teste próprio. E mexeria no
`RequestUploadInteractor`, dentro do raio de explosão do B2.

**Decisão: `videoId` é UUIDv4.** O §8.2 do PLAN foi emendado para dizer *"UUIDv4 — nunca sequence"*,
com nota apontando para esta seção. A propriedade que o §8.2 queria — **chave não adivinhável e
escopada por dono** — continua valendo, e com margem maior.

**Se algum dia o volume justificar o v7**, o lugar de mudar é um só: a linha
`UUID videoId = UUID.randomUUID()` do `RequestUploadInteractor`. Nada mais no sistema depende da forma
do UUID — o tipo é `UUID` da coluna ao presenter.

## Em produção, o que poderia mudar

Emissão num **IdP gerenciado** e verificação por **JWKS** (`mp.jwt.verify.publickey.location` apontando para o
endpoint do provedor), o que apaga a chave privada do cluster e traz rotação de graça. TTL curto com *refresh
token*, e `kid` nos cabeçalhos para permitir duas chaves válidas durante a troca. A chave sairia de `.secrets/`
para um gerenciador de segredos (Secrets Manager, Vault) com rotação automática e montagem por CSI driver.

## Evidências

| Data | Evidência |
|---|---|
| 2026-12-07 | Token assinado com a chave certa e **`iss` diferente** → **401**. É o que separa "a assinatura confere" de "o emissor confere", e prova que `mp.jwt.verify.issuer` está sendo imposto |
| 2026-12-07 | Token com `exp` no passado → **401**. Medido com 3600 s de folga, não com segundos: o SmallRye tolera `mp.jwt.verify.clock.skew`, 60 s por default, então um `exp` recém-vencido seria **aceito** e o teste ficaria verde mentindo |
| 2026-12-07 | Sem cabeçalho `Authorization` → **401** em `POST /videos` |
| 2026-12-07 | Login real devolve `tokenType: Bearer`, `expiresInSeconds: 3600`, e o `JWTParser` do SmallRye extrai `sub` **igual ao username**; o mesmo token é aceito em `GET /videos` |
| 2026-12-07 | `openapi.yaml` e `openapi.json` regenerados: `components.securitySchemes.bearerAuth` do tipo `http`/`bearer`/`JWT`, `security:` nas quatro rotas de `/videos`, nenhuma em `/auth/*`, e **zero** ocorrência de `X-Owner-Id` |
| 2026-12-07 | `openssl genpkey` emite PKCS#8 (`BEGIN PRIVATE KEY`), que é o formato que o SmallRye lê; o script aborta com instrução de conversão se encontrar outro |
| 2026-12-07 | `helm template charts/video-api` renderiza `defaultMode: 288` a partir de `0440` no `values.yaml` — 288 é 0440 em decimal, está correto, e não deve ser "consertado" para string |
| 2026-12-07 | `kubeconform -strict` nos 4 charts e nos manifestos do `fiapx-infra`: 25 recursos, 0 inválidos |
| 2026-12-27 | **Recontagem: são 29 recursos, não 25** — `video-api` 5, `video-processor` 4, `notifier` 4, `fiapx-web` 2 e `fiapx-infra/k8s/` 14, com `helm v3.21.4`. **E o inventário não mudou desde 12-07:** nenhum manifesto novo e nenhum `kind:` mexido nos charts ou em `k8s/` nesse intervalo, logo a linha acima era **subcontagem no dia em que foi registrada**, não número envelhecido. Os `0 inválidos` seguem valendo |

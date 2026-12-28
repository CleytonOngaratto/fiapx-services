# ADR-004 — Por que o cluster oficial é local, e por que o EKS não é aplicado

> Escrito em 2026-12-22, com as medições do Learner Lab de 2026-11-30 a 2026-12-05.

- **Status:** Aceita — decidida pelo dono em **2026-12-10** (G23), escrita aqui em 2026-12-22
- **Decisores:** dono do projeto, com análise e medições do assistente de IA
- **Relacionados:** [ADR-002 — JWT RS256 e as chaves](ADR-002-jwt-rs256-e-chaves.md) ·
  [`visao-geral.md`](../visao-geral.md) ·
  `fiapx-infra/terraform/` · `fiapx-infra/docs/arquitetura/local-vs-producao.md` ·
  `PLAN-FASE5.md` G2, G20, G23 e §5.8/§5.9 — documento de planejamento, **não versionado**

## Contexto

O edital permite *"Docker + Kubernetes ou Compose"* e **não exige nuvem**. Mesmo assim, a pergunta que
uma banca faz é previsível e justa: *vocês tinham uma conta AWS — por que o sistema não está rodando
nela?*

A conta existe. O AWS Learner Lab foi liberado em **2026-11-30**, conta `590184000494`, `us-east-1`, e
o EKS é tecnicamente viável nela: `LabEksClusterRole` e `LabEksNodeRole` já existem. Nada impede o
`terraform apply` — e é justamente por isso que a decisão de **não** aplicar precisa estar escrita.

## Decisão

**O Kubernetes local (minikube) é o ambiente oficial da entrega. O `terraform apply` do EKS não
acontece.** O bônus de nuvem entrega **o caminho escrito e auditável** — Terraform lido, este ADR, e a
linha correspondente no `local-vs-producao.md` — em vez de um cluster efêmero.

A decisão **antecipa** um portão que existia para 2027-01-13: em vez de esperar a data para descobrir
se sobrava tempo, o portão foi exercido em 2026-12-10, com a evidência já medida em mão.

## As medições que decidem — e todas cortam para o mesmo lado

| Medição | Consequência |
|---|---|
| **O control plane do EKS não é EC2, então não para no fim da sessão.** ~US$ 0,10/h ≈ **US$ 2,40/dia** ≈ US$ 72/mês | é o único recurso do lab que **cobra com a sessão fechada**. Todo o resto para ou é desprezível |
| **A credencial morre com a sessão** — medido em 2026-12-04: com a sessão nova, o `PUT` morre em **`403 InvalidAccessKeyId` com o perfil aparentemente certo**, e só volta depois de **reiniciar** a aplicação. Não se pode criar usuário IAM, então não existe chave de longa duração | **a demo no EKS não sobrevive a uma troca de sessão.** E o erro não diz *"sua sessão acabou"* — diz que a chave não existe, o que no meio de uma gravação lê como defeito do sistema |
| **IRSA é impossível:** `list-open-id-connect-providers` → `[]`, e o edital do lab diz *"You cannot create roles, except service-linked"* | nenhum pod assume role. A credencial do S3 vai em `Secret` — **exatamente a mesma forma do ambiente local** |
| **O orçamento não é legível por API:** `budgets describe-budgets` → `null` | o número só existe na UI. Qualquer `apply` depende de uma leitura manual do dono, que não é automatizável nem auditável |
| **≥ 20 instâncias desativam a conta** — texto do edital, não estimativa | a penalidade de errar não é uma cobrança: é **perder o lab inteiro, com tudo apagado** |

**A aritmética que fecha o caso.** Um cluster esquecido na janela das festas — 23/12 a 04/01, **13 dias
sem portão nenhum** para lembrar alguém de olhar — custa **~US$ 31 só de control plane**, contra um
orçamento de **~US$ 50** lido pelo dono na UI em 2026-12-02. Não é risco de nota; é a forma mais
plausível de perder o lab, e ela não tira ponto algum da entrega, porque o ambiente oficial é local.

**E há uma assimetria que o plano original não via.** O lab tem dois usos possíveis, com perfis de
risco opostos: o **S3 real** de-risca o **caminho principal** (o `PUT` assinado do navegador) e custa
centavos, sem criar recurso por hora; o **EKS** de-risca apenas o **bônus** e cobra parado. Tratá-los
como um item só — *"o lab AWS"* — era o erro. O S3 foi usado, e pegou três coisas que o ambiente local
não pega: assinatura inválida, URL expirada e origem de CORS errada.

## O argumento arquitetural, que é o mais forte e o menos óbvio

Porque **IRSA é impossível no lab**, o caminho do EKS usaria **a mesma forma de credencial que o
ambiente local**: chave estática montada em `Secret`. Zero mudança de adapter.

Isso significa que o `apply` **não demonstraria** a coisa que um deploy em nuvem normalmente
demonstra — identidade de carga de trabalho federada, sem chave. Ele reproduziria o desenho local
num lugar mais caro.

A tese de portabilidade do projeto — *"trocar de ambiente é mudar endpoint e credencial, não adapter"*
— continua valendo, e aqui ela se confirma **pelo motivo errado**: não porque o desenho é bom, mas
porque o lab nega o recurso que exigiria desenho diferente. Vale registrar assim, e não como mérito.

## Alternativas consideradas

| Alternativa | Por que não |
|---|---|
| **`apply`, gravar a demo no EKS, deixar de pé** | a credencial morre com a sessão. A demo quebraria na primeira regravação — e o roteiro **orça 2 a 3 tentativas** de gravação, então quebrar entre tomadas é o caso esperado, não o excepcional |
| **`apply`, screenshot, `destroy` na mesma sessão** | era o procedimento aprovado antes (G20), e segue descrito caso a decisão seja revista. Compra **um screenshot** ao preço de um `destroy` que, esquecido, custa a conta inteira. O ganho é de imagem; a perda é de instrumento |
| **Não escrever o Terraform** | o Terraform lido é o artefato mais barato do bônus: mostra o caminho **sem criar recurso nenhum**. Abrir mão dele economizaria nada e perderia o que a banca consegue ler |
| **Trocar o EKS por um orquestrador gerenciado mais barato** | o edital pede **Kubernetes**. Trocar o orquestrador para fugir do custo trocaria o requisito, não o resolveria |
| **Conta AWS pessoal, fora do lab** | põe cartão de crédito pessoal no caminho de um trabalho acadêmico, para provar um bônus explicitamente descartável |

## Consequências

**Positivas**

- **Custo e risco do lab vão a zero**, e o lab segue inteiro para o que de fato de-risca a entrega.
- O portão de 2027-01-13 foi **exercido 34 dias antes**, com medição em mão em vez de pressa.
- O bônus continua existindo como **fala no vídeo e artefato legível**, que é o que ele valia.

**Negativas — declaradas, não minimizadas**

- **Não há prova de que este Terraform aplica**, e isto continua valendo depois de 2026-12-24.
  Terraform lido não é Terraform aplicado: `validate` e `plan` não pegam quota de conta,
  disponibilidade de AZ, nem permissão que só falha em tempo de criação. Quem ler este caminho deve
  tratá-lo como **desenho revisado, não como execução verificada** — é a mesma distinção que o resto
  deste projeto faz entre *"existe"* e *"funciona"*.
- **Não existe screenshot de cluster na AWS**, e não existirá.
- Se a avaliação der ponto por nuvem **efetivamente rodando**, esse ponto não é marcado. A decisão
  aceita isso explicitamente, porque o edital não o exige.

## O que mudaria numa conta AWS real

Esta seção é metade do valor do ADR: ela é o que separa *"não fizemos"* de *"sabemos o que seria".*

| Hoje, no desenho local | Numa conta real |
|---|---|
| Credencial do S3 como **chave estática em `Secret`** | **IRSA**: `ServiceAccount` anotada com a role e OIDC provider do cluster. **Sem código novo:** o produtor do presigner já tem o modo `default`, que instancia o `DefaultCredentialsProvider` ([`S3PresignerProducer.java`](../../../video-api/src/main/java/br/com/fiap/fiapx/video/infrastructure/config/S3PresignerProducer.java)) — e é esse provedor que lê o token projetado do IRSA. A troca é de **uma propriedade**, não de adapter |
| Credencial expira com a sessão do lab | credencial rotacionada pela própria AWS, sem expiração de sessão |
| Imagens construídas **à mão no host** e carregadas no nó por `docker save \| docker exec -i minikube docker load` — **não há GHCR nem registry nenhum**, e nenhum workflow publica imagem | **ECR**, alimentado pela CI |
| Volumes na storage class do minikube | **EBS gp3**, com snapshot |
| Acesso por `NodePort` / `port-forward` | **ALB Ingress**, com certificado gerenciado |
| Postgres e RabbitMQ em container no cluster | **RDS** para o banco; o RabbitMQ seguiria no cluster, porque o Amazon MQ **não está** no allowlist do lab — numa conta real ele seria a escolha natural |
| Control plane é risco de perder a conta | custo operacional ordinário: US$ 72/mês não é material fora de um orçamento de US$ 50 |

## O que este ADR **não** afirma

- **Não afirma que o sistema roda no EKS.** Afirma que o caminho está escrito e que nada no código o
  impede. São coisas diferentes, e a diferença é o ponto desta seção.
- **Não afirma que o custo do EKS é proibitivo.** Ele é proibitivo **dentro de um lab de US$ 50 com
  penalidade de desativação** — não numa conta real.
- **Não afirma que a decisão é irreversível.** As três travas continuam escritas: ler o orçamento na UI
  antes de qualquer `apply`; `apply` e `destroy` **na mesma sessão, no mesmo dia**; e nada de EKS na
  janela das festas. Elas descrevem o que fazer **se** a decisão for revista.

## Estado do Terraform — escrito em 2026-12-24

⚠️ **Isto corrige o que esta seção dizia em 2026-12-22**, quando ela se chamava *"Estado do Terraform,
em 2026-12-22"* e afirmava: *"O Terraform ainda não foi escrito … das três partes, esta é a que
falta."* **Ele foi escrito**, está em `fiapx-infra/terraform/`, e a G23 fecha — nos termos dela, que
são *Terraform escrito (lido, não aplicado) + este ADR + linha no `local-vs-producao.md`*.

E ele não ficou só escrito. **Medido em 2026-12-24:** `fmt -check` limpo · `init -backend=false` com o
provider `hashicorp/aws` **v6.75.0** · `validate` devolvendo `Success! The configuration is valid.` ·
e as duas guardas do lab **provadas falhando** — `node_instance_type=t3.xlarge` e `node_max_size=9`
são recusadas por blocos `validation`, que transformam os limites do Learner Lab em regra executável
em vez de comentário. **A CI do `fiapx-infra` lê o diretório em todo PR**, com `-backend=false`
justamente para não poder criar nada.

**Um achado do próprio exercício reforça este ADR por uma terceira via.** O `terraform plan` com
valores legítimos parou em **`ExpiredToken: The security token included in the request is expired`**:
a credencial do lab já estava morta. Isso prova as duas coisas ao mesmo tempo — que ler o Terraform
não cria recurso algum, e que **a credencial morre com a sessão**, que é a medição central desta
decisão.

## Evidências

| Data | Evidência |
|---|---|
| 2026-11-30 | Allowlist do lab medido, não lido: `LabEksClusterRole` e `LabEksNodeRole` existem (EKS viável); `list-open-id-connect-providers` → `[]` (IRSA impossível); `budgets describe-budgets` → `null` (orçamento só na UI); limites de instância `nano`–`large`, máx. 9 EC2 |
| 2026-12-02 | Saldo do orçamento lido **pelo dono na UI do lab**: perto dos US$ 50 inteiros. É o único dado desta decisão que nenhuma API devolve |
| 2026-12-04 | **O recurso persiste; quem o acessa, não.** O bucket criado na véspera reapareceu intacto, com `get-bucket-cors` devolvendo a regra — mas a aplicação precisou ser **reiniciada**, porque o `DefaultCredentialsProvider` lê o `~/.aws/credentials` **na partida e guarda**. Sem reiniciar: `403 InvalidAccessKeyId` |
| 2026-12-03 | O S3 real pega o que o ambiente local não pega: `Content-Type` diferente do assinado → `403 SignatureDoesNotMatch`; URL de 60 s usada 125 s depois → `403 AccessDenied` *"Request has expired"*; preflight de origem não liberada → `403`. **É este o uso do lab que valeu a pena** |
| 2026-12-05 | O S3 real anota a expiração do ciclo de vida no `PUT` **e** no `HEAD`, nomeando a regra que casou — o que o S3Mock aceita e não aplica |
| 2026-12-24 | **O Terraform foi escrito e lido pela ferramenta, não só por humano:** `fmt -check` limpo, `init -backend=false` com provider AWS v6.75.0, `validate` em `Success!`, e as duas guardas do lab recusando `t3.xlarge` e `max_size=9`. O `plan` com valores legítimos parou em `ExpiredToken` — nada foi criado, e a credencial do lab estava morta |

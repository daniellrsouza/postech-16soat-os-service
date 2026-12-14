# Arquitetura — Fase 4 (microsserviços + saga)

Oficina mecânica, Tech Challenge da pós FIAP 16SOAT. Na Fase 4 o monolito da Fase 3 foi dividido em
três microsserviços que conversam por mensageria e coordenam a ordem de serviço (OS) com uma
**saga orquestrada**.

## Serviços

| Serviço | Responsabilidade | Banco | Repositório |
|---|---|---|---|
| **os-service** | abertura e acompanhamento da OS, cadastro de clientes e veículos, acesso (login de funcionários), **orquestrador da saga** | PostgreSQL (`tech_challenge_<env>`) | [postech-16soat-os-service](https://github.com/daniellrsouza/postech-16soat-os-service) |
| **billing-service** | orçamento (inicial e adicional), aprovação/recusa, pagamento no Mercado Pago, estorno | PostgreSQL (`billing_<env>`) | [postech-16soat-billing-service](https://github.com/daniellrsouza/postech-16soat-billing-service) |
| **execution-service** | fila de execução, diagnóstico com catálogo de serviços e peças, reparo, estoque | **DynamoDB** | [postech-16soat-execution-service](https://github.com/daniellrsouza/postech-16soat-execution-service) |

Cada serviço tem o próprio banco e nenhum lê o banco de outro (D5). Os dois PostgreSQL são
databases separados, com usuários separados, na mesma instância RDS (custo do AWS Academy).

Infraestrutura e autenticação continuam nos repositórios da Fase 3:
[infra-k8s](https://github.com/daniellrsouza/postech-16soat-infra-k8s) (rede, EKS, NLB, API
Gateway, filas, tópicos, tabelas DynamoDB, ECR),
[infra-db](https://github.com/daniellrsouza/postech-16soat-infra-db) (RDS, databases, segredos) e
[lambda](https://github.com/daniellrsouza/postech-16soat-lambda) (autenticação por CPF, Lambda
Authorizer e rotas do API Gateway).

## Diagrama

```mermaid
flowchart LR
    C[Cliente / funcionário] -->|HTTPS + JWT| GW[API Gateway HTTP API<br/>por ambiente]
    MP[Mercado Pago] -->|webhook x-signature| GW
    GW -.->|valida JWT| AZ[Lambda authorizer]
    GW -->|POST /auth/cpf| AUTH[Lambda auth-cpf]
    AUTH -->|GET /internal/clientes/cpf<br/>token SISTEMA| NLB
    GW -->|VPC Link| NLB[NLB interno<br/>1 listener por serviço]

    subgraph EKS["Amazon EKS (namespaces homolog e prod)"]
        OS[os-service<br/>orquestrador]
        BI[billing-service]
        EX[execution-service]
    end

    NLB --> OS & BI & EX

    OS -->|comandos| Q1[[SQS execution-commands]] --> EX
    OS -->|comandos| Q2[[SQS billing-commands]] --> BI
    EX -->|eventos| T1{{SNS execution-events}}
    BI -->|eventos| T2{{SNS billing-events}}
    T1 & T2 --> Q3[[SQS os-saga-events]] --> OS

    OS --> PG1[(RDS PostgreSQL<br/>tech_challenge_env)]
    BI --> PG2[(RDS PostgreSQL<br/>billing_env)]
    EX --> DDB[(DynamoDB<br/>ordens · catálogo · mensagens)]
    BI -->|preferência, consulta, refund| MP
    OS & BI & EX -.->|APM e logs| NR[New Relic]
```

Toda fila tem DLQ (5 tentativas). Os nomes levam o prefixo do ambiente (`homolog-`, `prod-`).

## Saga da ordem de serviço

Fluxo feliz: **OS aberta → diagnóstico → orçamento → aprovação + pagamento → reparo → OS
finalizada**. Durante o reparo, o mecânico pode pedir um **orçamento adicional** (sub-saga): se o
cliente aprova e paga, o reparo continua com as peças novas; se recusa, o reparo continua sem elas e
a OS **não** é cancelada.

| Falha | Compensação |
|---|---|
| Cliente recusa o orçamento inicial | execução cancelada |
| Pagamento inicial recusado | orçamento cancelado + execução cancelada |
| Reparo falha (ex.: peça sem estoque) | execução cancelada (peças devolvidas ao estoque) + **estorno** dos pagamentos no Mercado Pago |
| Cancelamento manual pelo funcionário | os comandos da etapa em que a saga está |

Contratos de mensagens, máquina de estados e tabela completa de compensações:
[saga-contratos.md](saga-contratos.md).

### Por que orquestração (e não coreografia)

- **O fluxo tem muitos passos e ramificações** (orçamento adicional, três tipos de falha, cancelamento
  manual). Com orquestração, a regra fica em um lugar só: a máquina de estados do os-service.
  Em coreografia, cada serviço precisaria conhecer os eventos dos outros e o fluxo ficaria espalhado.
- **Compensação explícita**: o orquestrador sabe em que etapa a saga está e manda exatamente os
  comandos de compensação daquela etapa, registrando cada passo (`saga_ordem_servico` +
  `saga_passos`). O estado da saga é consultável em `GET /api/v1/ordens-servico/saga?id=`.
- **O os-service já era o dono da OS e do status que o cliente acompanha**, então ele é o lugar natural
  para decidir a próxima etapa e atualizar o status a cada evento.
- **Participantes simples e desacoplados**: billing e execution só recebem comandos na própria fila e
  publicam eventos no próprio tópico. Não sabem que existe uma saga nem quem consome os eventos.
- O custo é um ponto central de coordenação; ele é mitigado por mensageria assíncrona com DLQ,
  consumidores idempotentes e pelo estado da saga persistido no banco (o os-service pode reiniciar
  no meio da saga sem perder o andamento).

### Garantias

- Entrega *at-least-once* do SQS: todo consumidor é **idempotente pelo `messageId`** (tabela de
  mensagens processadas no PostgreSQL; tabela com TTL no DynamoDB).
- Eventos de uma saga já encerrada são ignorados.
- Webhook do Mercado Pago idempotente pelo id do pagamento; pagamento aprovado para um orçamento que
  já não está aprovado é estornado automaticamente.
- Baixa de estoque atômica no DynamoDB (`TransactWriteItems` com condição de quantidade).
- `correlationId` propagado do `X-Correlation-Id` da requisição para todas as mensagens.

## Segurança

- JWT HS256 com o mesmo `JWT_SECRET` por ambiente (SSM) em todos os serviços e nas Lambdas; claim
  `role` (`ADMIN`, `FUNCIONARIO`, `CLIENTE`, `SISTEMA`).
- O cliente se autentica pelo CPF na Lambda `auth-cpf`, que consulta o os-service por um endpoint
  interno restrito à role `SISTEMA` (D7) e não acessa mais o banco.
- Webhook do Mercado Pago validado por HMAC-SHA256 (`x-signature`) com comparação em tempo
  constante. Credenciais do Mercado Pago são de **teste** e ficam em GitHub Secrets.
- Pods sem chaves AWS: usam a `LabRole` do nó (restrição do AWS Academy).

## Qualidade e entrega

| Serviço | Cobertura de linhas | Testes |
|---|---|---|
| os-service | 96,0% | 511 unitários + 52 de integração; BDD (Cucumber) do fluxo completo da saga com 6 cenários |
| billing-service | 97,9% | 49 |
| execution-service | 98,1% | 25 |

Cada repositório tem pipeline com gate de 80% (`jacoco:check`), SonarCloud, imagem no ECR e deploy
no EKS (`develop` → homolog, `main` → prod).

## Custo (conta de estudante, US$ 50/mês)

SQS, SNS e DynamoDB on-demand ficam no free tier no volume do trabalho. Os 3 serviços dividem os
mesmos 2 nós do EKS (homolog com 1 réplica de cada; prod com HPA 2–4), o mesmo NLB (um listener a
mais por serviço, sem custo de NLB novo) e a mesma instância RDS. O desenvolvimento roda localmente
(Docker Compose + LocalStack); a AWS é ligada só para validar o deploy e gravar o vídeo.

## Decisões

ADRs da Fase 4 em [adr/](adr/). As da Fase 3 (ADR-001 a ADR-011) estão no
[repositório da Fase 3](https://github.com/daniellrsouza/postech-16soat-app/tree/main/docs/adr).

# ADRs — Fase 4

| ADR | Decisão | Status |
|---|---|---|
| [ADR-012](ADR-012-tres-microsservicos.md) | Três microsserviços com fronteira por responsabilidade | Aceita |
| [ADR-013](ADR-013-saga-orquestrada.md) | Saga orquestrada pelo os-service | Aceita |
| [ADR-014](ADR-014-mensageria-sns-sqs.md) | Mensageria com SNS e SQS | Aceita |
| [ADR-015](ADR-015-dynamodb-no-execution.md) | DynamoDB no execution-service, PostgreSQL no os e no billing | Aceita |
| [ADR-016](ADR-016-rds-compartilhado-database-por-servico.md) | Mesmo RDS, database e usuário por serviço | Aceita |
| [ADR-017](ADR-017-infra-reusada-listener-por-servico.md) | Infra da Fase 3 reusada, um listener do NLB por serviço | Aceita (D6); roteamento proposto |
| [ADR-018](ADR-018-lambda-consulta-os-service.md) | Lambda de CPF consulta o cliente no os-service com token de serviço | Aceita |
| [ADR-019](ADR-019-mercado-pago-checkout-pro.md) | Mercado Pago Checkout Pro em sandbox | Aceita |

ADRs da Fase 3 (ADR-001 a ADR-011): [postech-16soat-app/docs/adr](https://github.com/daniellrsouza/postech-16soat-app/tree/main/docs/adr).

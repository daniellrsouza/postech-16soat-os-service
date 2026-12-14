# ADR-015: DynamoDB no execution-service, PostgreSQL no os e no billing

- **Status:** Aceita
- **Decisão do Daniel:** D4
- **Data:** 2026-12-13

## Contexto

O enunciado pede ao menos um banco SQL e um NoSQL.

## Decisão

**DynamoDB** (on-demand) no execution-service: tabelas de ordens de execução (`osId`), catálogo (`tipo` + `id`) e mensagens processadas (TTL de 7 dias). **PostgreSQL** no os-service e no billing-service.

## Consequências

A execução é acessada sempre pela chave e guarda os itens no próprio documento; não há junções. A baixa de estoque usa `TransactWriteItems` condicional, sem risco de estoque negativo. Orçamento e pagamento ficam em SQL por exigirem consistência e consultas por OS; a OS mantém o schema e as migrations da Fase 3.

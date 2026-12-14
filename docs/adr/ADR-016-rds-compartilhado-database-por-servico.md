# ADR-016: Mesmo RDS, database e usuário por serviço

- **Status:** Aceita
- **Decisão do Daniel:** D5
- **Data:** 2026-12-13

## Contexto

Cada serviço deve ter o próprio banco, mas uma segunda instância RDS pesaria no orçamento de US$ 50/mês.

## Decisão

Uma instância RDS. O os-service mantém `tech_challenge_<env>`; o billing ganha `billing_<env>` com usuário próprio, criado pelo Job de bootstrap do infra-db. O usuário de um serviço não tem `CONNECT` no database do outro.

## Consequências

Isolamento lógico de dados com custo zero adicional. Os serviços compartilham a capacidade da instância (pool do Hikari reduzido para 4 conexões por pod).

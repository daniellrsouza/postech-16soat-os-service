# ADR-018: Lambda de CPF consulta o cliente no os-service com token de serviço

- **Status:** Aceita
- **Decisão do Daniel:** D7
- **Data:** 2026-12-14

## Contexto

Na Fase 3 a Lambda `auth-cpf` lia a tabela de clientes direto no RDS. Com microsserviços, o banco é privado do os-service.

## Decisão

A Lambda assina um JWT curto (`role: SISTEMA`, 60 s) com o `JWT_SECRET` do ambiente e chama `GET /internal/clientes/{cpf}` no os-service pelo NLB interno. O endpoint devolve só `id` e `status` e recusa qualquer outra role. A Lambda usa um security group próprio que só sai para o NodePort do os-service.

## Consequências

Remove o acesso direto ao banco e a dependência do driver PostgreSQL na Lambda, sem segredo novo. O endpoint fica protegido mesmo se alcançado pelo API Gateway. A autenticação de clientes passa a depender do os-service estar no ar.

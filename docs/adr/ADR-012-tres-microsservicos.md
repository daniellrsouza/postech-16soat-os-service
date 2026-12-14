# ADR-012: Três microsserviços com fronteira por responsabilidade

- **Status:** Aceita
- **Decisão do Daniel:** D1
- **Data:** 2026-12-13

## Contexto

O enunciado da Fase 4 pede no mínimo três microsserviços. O monolito da Fase 3 já era hexagonal, com contextos (atendimento, cadastro, acompanhamento, acesso, orçamento, execução, estoque).

## Decisão

Três serviços: **os-service** (atendimento, cadastro, acompanhamento e acesso), **billing-service** (orçamento e pagamento) e **execution-service** (diagnóstico, execução e estoque). Cada um com repositório, banco, pipeline e deploy próprios.

## Consequências

Os limites seguem as capacidades de negócio do enunciado e os contextos que já existiam, então a extração foi de código pronto e testado. Cadastro e acesso ficaram com a OS porque mudam junto com ela e não justificam um serviço a mais no orçamento do lab. Orçamento passou a depender de dados vindos por mensagem, não de leitura no banco da OS.

# ADR-019: Mercado Pago Checkout Pro em sandbox

- **Status:** Aceita
- **Decisão do Daniel:** D8
- **Data:** 2026-12-13

## Contexto

O enunciado pede integração com o Mercado Pago.

## Decisão

Ao aprovar o orçamento, o billing cria uma **preferência de Checkout Pro** (`external_reference` = id do orçamento) e devolve o link de pagamento. O resultado chega pelo **webhook**, validado pela assinatura `x-signature`, e é confirmado em `GET /v1/payments/{id}`. Compensação por **refund** (`POST /v1/payments/{id}/refunds` com chave de idempotência). Credenciais de teste em GitHub Secrets; localmente, modo `simulado`.

## Consequências

Integração por REST simples, testada com WireMock. O webhook precisa de rota pública no API Gateway. Sem credencial real não há cobrança de verdade.

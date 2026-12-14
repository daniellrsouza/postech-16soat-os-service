# ADR-014: Mensageria com SNS e SQS

- **Status:** Aceita
- **Decisão do Daniel:** D3
- **Data:** 2026-12-13

## Contexto

Os serviços precisam trocar comandos e eventos de forma assíncrona e confiável, na AWS do lab (só `LabRole`) e localmente sem custo.

## Decisão

Comandos vão direto para uma **fila SQS** por participante (`execution-commands`, `billing-commands`). Eventos saem por **tópicos SNS** (`execution-events`, `billing-events`) assinados pela fila `os-saga-events` com *raw delivery*. Toda fila com DLQ (5 tentativas). Spring Cloud AWS 3.4 nos serviços e LocalStack no desenvolvimento.

## Consequências

Serviço gerenciado, cobrado por requisição (free tier no volume do trabalho), sem broker para operar no cluster. SNS permite novos assinantes sem mudar os produtores. Entrega *at-least-once* exige idempotência pelo `messageId` em todos os consumidores.

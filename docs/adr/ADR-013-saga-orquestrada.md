# ADR-013: Saga orquestrada pelo os-service

- **Status:** Aceita
- **Decisão do Daniel:** D2, D11, D12
- **Data:** 2026-12-13

## Contexto

A OS atravessa os três serviços (diagnóstico → orçamento → pagamento → reparo) e precisa de compensação quando algo falha. Há ainda o orçamento adicional durante o reparo.

## Decisão

Saga **orquestrada** pelo os-service: ele guarda o estado (`saga_ordem_servico`, `saga_passos`), manda comandos para a fila de cada participante e reage aos eventos. O diagnóstico (itens com preço do catálogo) fica no execution-service (D11). O orçamento adicional é uma sub-saga durante o reparo; a recusa não cancela a OS (D12).

## Consequências

A regra do fluxo fica em uma máquina de estados só, testada por unidade e por BDD (6 cenários). Participantes não conhecem a saga. O orquestrador vira ponto central; mitigado por estado persistido, filas com DLQ e consumidores idempotentes. Detalhes em [arquitetura-fase4.md](../arquitetura-fase4.md) e [saga-contratos.md](../saga-contratos.md).

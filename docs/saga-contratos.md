# Saga da OS — contratos de mensagens (Fase 4)

Fonte única dos contratos entre os-service (orquestrador), execution-service e
billing-service. Decisões de base: D2 (saga orquestrada pelo os-service), D3 (SNS + SQS),
D11 (diagnóstico no execution), D12 (orçamento ADICIONAL como sub-saga).

## Topologia

| Recurso | Tipo | Produtor | Consumidor |
|---|---|---|---|
| `execution-commands` (+ DLQ) | SQS | os-service | execution-service |
| `billing-commands` (+ DLQ) | SQS | os-service | billing-service |
| `execution-events` | SNS | execution-service | fila `os-saga-events` |
| `billing-events` | SNS | billing-service | fila `os-saga-events` |
| `os-saga-events` (+ DLQ) | SQS (assinante dos 2 tópicos, *raw message delivery*) | — | os-service |

Comandos vão direto para a fila do participante (o orquestrador sabe quem executa cada
passo). Eventos saem por SNS para permitir outros assinantes (ex.: notificações) sem mudar
os produtores. Localmente tudo roda no LocalStack; na AWS com a `LabRole` (custo ≈ 0).

Entrega é *at-least-once*: todo consumidor é idempotente pelo `messageId` (tabela/registro
de mensagens processadas) e ignora mensagem de saga já encerrada.

## Envelope (JSON, igual para comandos e eventos)

```json
{
  "messageId": "uuid",
  "tipo": "GerarOrcamento",
  "sagaId": "uuid",
  "osId": 202600001,
  "correlationId": "id propagado do X-Correlation-Id da requisição que abriu a OS",
  "ocorridoEm": "2027-01-05T13:00:00Z",
  "dados": { }
}
```

O `correlationId` também vai como atributo de mensagem (`correlationId`) para o New Relic
amarrar o trace distribuído.

## Comandos (os-service → participante)

| Tipo | Fila | `dados` |
|---|---|---|
| `IniciarDiagnostico` | execution | `clienteId`, `veiculoId`, `queixaCliente`, `urgente` |
| `ExecutarReparo` | execution | `orcamentoId` |
| `ResponderOrcamentoAdicional` | execution | `orcamentoId`, `aprovado` (bool) |
| `CancelarExecucao` | execution | `motivo` (compensação: libera peças reservadas e tira a OS da fila) |
| `GerarOrcamento` | billing | `tipo` (`INICIAL`/`ADICIONAL`), `clienteId`, `emailCliente`, `itens[]` |
| `CancelarOrcamento` | billing | `motivo` (compensação: cancela orçamentos pendentes e cobranças abertas) |
| `EstornarPagamentos` | billing | `motivo` (compensação: refund no Mercado Pago de tudo que foi pago na OS) |

Item de orçamento: `{ "tipo": "SERVICO"|"PECA", "itemId": "uuid", "descricao": "...", "quantidade": 1, "precoUnitario": 120.00 }`.

## Eventos (participante → os-service)

| Tipo | Origem | `dados` |
|---|---|---|
| `DiagnosticoIniciado` | execution | — |
| `DiagnosticoConcluido` | execution | `itens[]` |
| `ReparoIniciado` | execution | `orcamentoId` |
| `OrcamentoAdicionalSolicitado` | execution | `itens[]` |
| `ReparoConcluido` | execution | — |
| `ReparoFalhou` | execution | `motivo` |
| `ExecucaoCancelada` | execution | — |
| `OrcamentoGerado` | billing | `orcamentoId`, `tipo`, `valorTotal` |
| `OrcamentoAprovado` | billing | `orcamentoId`, `tipo` |
| `OrcamentoRecusado` | billing | `orcamentoId`, `tipo` |
| `PagamentoConfirmado` | billing | `orcamentoId`, `tipo`, `valor`, `pagamentoId` |
| `PagamentoRecusado` | billing | `orcamentoId`, `tipo`, `motivo` |
| `PagamentosEstornados` | billing | `valor` |
| `OrcamentoCancelado` | billing | — |

## Máquina de estados do orquestrador

| Etapa da saga | Evento recebido | Ação do orquestrador | Status da OS |
|---|---|---|---|
| (abertura) | OS criada (REST) | `IniciarDiagnostico` | RECEBIDA |
| DIAGNOSTICO | `DiagnosticoIniciado` | — | EM_DIAGNOSTICO |
| DIAGNOSTICO | `DiagnosticoConcluido` | `GerarOrcamento(INICIAL)` | EM_DIAGNOSTICO |
| ORCAMENTO | `OrcamentoGerado(INICIAL)` | — | AGUARDANDO_APROVACAO |
| ORCAMENTO | `OrcamentoAprovado(INICIAL)` | — | AGUARDANDO_PAGAMENTO |
| PAGAMENTO | `PagamentoConfirmado(INICIAL)` | `ExecutarReparo` | EM_EXECUCAO |
| REPARO | `OrcamentoAdicionalSolicitado` | `GerarOrcamento(ADICIONAL)` | EM_EXECUCAO |
| REPARO | `PagamentoConfirmado(ADICIONAL)` | `ResponderOrcamentoAdicional(true)` | EM_EXECUCAO (soma valor) |
| REPARO | `OrcamentoRecusado`/`PagamentoRecusado(ADICIONAL)` | `ResponderOrcamentoAdicional(false)` | EM_EXECUCAO |
| REPARO | `ReparoConcluido` | saga CONCLUIDA | FINALIZADA |

### Compensações

| Falha | Etapa | Compensação | Resultado |
|---|---|---|---|
| `OrcamentoRecusado(INICIAL)` | ORCAMENTO | `CancelarExecucao` | OS CANCELADA, saga COMPENSADA |
| `PagamentoRecusado(INICIAL)` | PAGAMENTO | `CancelarOrcamento` + `CancelarExecucao` | OS CANCELADA, saga COMPENSADA |
| `ReparoFalhou` | REPARO | `CancelarExecucao` + `EstornarPagamentos` | OS CANCELADA, saga COMPENSANDO → COMPENSADA ao receber `PagamentosEstornados` |
| Cancelamento manual (funcionário) | qualquer antes de FINALIZADA | comandos conforme a etapa (acima) | idem |

Fora do escopo do PDF (sugestão para depois): timeout por etapa e outbox transacional.
